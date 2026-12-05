package forge.tools.saveeditor;

import javax.swing.*;
import javax.swing.event.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.*;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

/** Separate Chinese desktop window; game is never started by this tool. */
public final class EditorMain extends JFrame {
    private final Path game;
    private CardCatalog catalog;
    private SaveEditor.Document document;
    private final JButton open = new JButton("选择冒险存档…");
    private final JButton apply = new JButton("备份并保存修改");
    private final JButton add = new JButton("加入待添加列表 →");
    private final JButton remove = new JButton("移除选中项");
    private final JLabel fileLabel = new JLabel("尚未打开存档");
    private final JLabel detail = new JLabel("请选择游戏 data/adventure 下的 .sav 文件");
    private final JLabel status = new JLabel("正在读取游戏卡库，请稍候…");
    private final JCheckBox changeGold = new JCheckBox("将金币设置为");
    private final JSpinner gold = new JSpinner(new SpinnerNumberModel(0, 0, SaveEditor.MAX_GOLD, 100));
    private final JSpinner amount = new JSpinner(new SpinnerNumberModel(1, 1, SaveEditor.MAX_CARD_AMOUNT, 1));
    private final JTextField search = new JTextField();
    private final DefaultListModel<CardCatalog.Card> results = new DefaultListModel<>();
    private final JList<CardCatalog.Card> list = new JList<>(results);
    private final DefaultTableModel cartModel = new DefaultTableModel(new Object[]{"待添加卡牌", "数量"}, 0) {
        @Override public boolean isCellEditable(int row, int col) { return false; }
    };
    private final JTable cart = new JTable(cartModel);
    private final List<SaveEditor.Addition> pending = new ArrayList<>();
    private boolean busy;

    private EditorMain(Path game) {
        super("Forge 冒险存档修改器 · 金币与卡牌");
        this.game = game;
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        JPanel page = new JPanel(new BorderLayout(12, 12));
        page.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        JPanel top = new JPanel(); top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        top.add(new JLabel("关闭游戏后操作。保存时自动保留原存档备份；添加的卡牌进入收藏，不自动改动套牌。"));
        JPanel fileRow = new JPanel(new BorderLayout(12, 0)); fileRow.add(open, BorderLayout.WEST); fileRow.add(fileLabel);
        fileRow.setBorder(BorderFactory.createEmptyBorder(12, 0, 8, 0)); top.add(fileRow); top.add(detail);
        JPanel goldRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 8));
        gold.setPreferredSize(new Dimension(180, 30)); goldRow.add(changeGold); goldRow.add(gold);
        goldRow.add(new JLabel("不勾选则保留原金币")); top.add(goldRow); page.add(top, BorderLayout.NORTH);

        JPanel left = new JPanel(new BorderLayout(8, 8));
        JPanel searchBox = new JPanel(new BorderLayout(4, 4));
        searchBox.add(new JLabel("搜索中文或英文卡名（最多显示 200 条）"), BorderLayout.NORTH); searchBox.add(search);
        left.add(searchBox, BorderLayout.NORTH); left.add(new JScrollPane(list));
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setFixedCellHeight(28);
        JPanel addRow = new JPanel(new FlowLayout(FlowLayout.LEFT));
        amount.setPreferredSize(new Dimension(100, 30)); addRow.add(new JLabel("数量")); addRow.add(amount); addRow.add(add);
        left.add(addRow, BorderLayout.SOUTH);
        JPanel right = new JPanel(new BorderLayout(8, 8)); right.add(new JLabel("本次待添加卡牌"), BorderLayout.NORTH);
        cart.setRowHeight(28); right.add(new JScrollPane(cart)); right.add(remove, BorderLayout.SOUTH);
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, left, right);
        split.setResizeWeight(0.55); left.setMinimumSize(new Dimension(250, 180)); right.setMinimumSize(new Dimension(230, 180));
        page.add(split);
        JPanel bottom = new JPanel(new BorderLayout(8, 8)); bottom.add(status); bottom.add(apply, BorderLayout.EAST);
        page.add(bottom, BorderLayout.SOUTH); setContentPane(page);
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setSize(Math.min(1050, screen.width), Math.min(700, screen.height));
        setMinimumSize(new Dimension(Math.min(780, screen.width), Math.min(520, screen.height)));
        setLocationRelativeTo(null);

        open.addActionListener(e -> chooseSave());
        add.addActionListener(e -> queueCard());
        remove.addActionListener(e -> {
            int row = cart.getSelectedRow();
            if (row >= 0) { pending.remove(row); cartModel.removeRow(row); updateControls(); }
        });
        apply.addActionListener(e -> save());
        changeGold.addActionListener(e -> updateControls());
        search.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { findCards(); }
            public void removeUpdate(DocumentEvent e) { findCards(); }
            public void changedUpdate(DocumentEvent e) { findCards(); }
        });
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) {
                if (busy) { JOptionPane.showMessageDialog(EditorMain.this, "当前操作尚未结束，请稍候。"); return; }
                if (!discardConfirmed()) return;
                if (document != null) document.close();
                dispose(); System.exit(0);
            }
        });
        task("正在读取游戏卡库，请稍候…", () -> new CardCatalog(game), value -> {
            catalog = value; findCards(); status.setText("已读取 " + catalog.size() + " 种卡牌，请选择存档。");
        });
    }

    private boolean discardConfirmed() {
        return pending.isEmpty() && !changeGold.isSelected() || JOptionPane.showConfirmDialog(this,
                "尚有未保存的修改，是否放弃这些修改？", "未保存修改", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION;
    }

    private void chooseSave() {
        if (!discardConfirmed()) return;
        JFileChooser chooser = new JFileChooser(game.resolve("data/adventure").toFile());
        chooser.setFileFilter(new FileNameExtensionFilter("Forge 冒险存档 (*.sav)", "sav"));
        chooser.setAcceptAllFileFilterUsed(false);
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        Path selected = chooser.getSelectedFile().toPath();
        task("正在读取存档…", () -> SaveEditor.open(selected), this::showDocument);
    }

    private void showDocument(SaveEditor.Document value) {
        if (document != null) document.close();
        document = value;
        pending.clear(); cartModel.setRowCount(0); changeGold.setSelected(false);
        gold.setValue(Math.max(0, Math.min(SaveEditor.MAX_GOLD, document.gold)));
        fileLabel.setText(document.path.getFileName().toString()); fileLabel.setToolTipText(document.path.toString());
        detail.setText("角色：" + document.playerName + "    金币：" + document.gold + "    收藏记录：" + document.cardRecords());
        status.setText("已打开：" + document.saveName());
    }

    private void findCards() {
        results.clear();
        if (catalog == null) return;
        for (CardCatalog.Card card : catalog.search(search.getText(), 200)) results.addElement(card);
        if (!results.isEmpty()) list.setSelectedIndex(0);
    }

    private void queueCard() {
        CardCatalog.Card card = list.getSelectedValue();
        if (card == null) return;
        try { amount.commitEdit(); }
        catch (java.text.ParseException e) { error("请输入有效的卡牌数量。"); return; }
        int count = ((Number) amount.getValue()).intValue();
        if (count < 1 || count > SaveEditor.MAX_CARD_AMOUNT) { error("卡牌数量超出范围。"); return; }
        if (pending.size() >= 1000) { error("一次最多添加 1000 项。"); return; }
        pending.add(new SaveEditor.Addition(card.request(), count)); cartModel.addRow(new Object[]{card.toString(), count});
        updateControls();
    }

    private void save() {
        try { gold.commitEdit(); }
        catch (java.text.ParseException e) { error("请输入有效的金币数量。"); return; }
        Integer target = changeGold.isSelected() ? ((Number) gold.getValue()).intValue() : null;
        List<SaveEditor.Addition> additions = List.copyOf(pending);
        long count = additions.stream().mapToLong(SaveEditor.Addition::amount).sum();
        String summary = "存档：" + document.path + "\n"
                + (target == null ? "金币保持不变" : "金币：" + document.gold + " → " + target)
                + "\n添加卡牌：" + count + " 张，共 " + additions.size() + " 项\n\n将先自动备份，再保存这些修改。";
        if (JOptionPane.showConfirmDialog(this, summary, "确认本次修改", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        task("正在备份、写入并校验存档…", () -> SaveEditor.apply(document, target, additions, catalog, game), backup -> {
            // Clear the pending operation before reopening so a refresh failure cannot apply it twice.
            pending.clear(); cartModel.setRowCount(0); changeGold.setSelected(false);
            Path saved = document.path;
            try { showDocument(SaveEditor.open(saved)); }
            catch (Exception e) {
                document.close(); document = null; error("修改已保存，但重新读取失败：" + e.getMessage());
            }
            status.setText("保存成功，备份：" + backup.getFileName());
            JOptionPane.showMessageDialog(this, "修改已保存。重新启动游戏并读取此存档即可。\n备份位置：\n" + backup,
                    "保存完成", JOptionPane.INFORMATION_MESSAGE);
        });
    }

    private <T> void task(String text, Callable<T> work, Consumer<T> done) {
        busy = true; status.setText(text); updateControls();
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return work.call(); }
            @Override protected void done() {
                try { done.accept(get()); }
                catch (Exception e) {
                    Throwable cause = e.getCause() == null ? e : e.getCause();
                    cause.printStackTrace(); status.setText("操作未完成：" + cause.getMessage()); error(cause.getMessage());
                } finally { busy = false; updateControls(); }
            }
        }.execute();
    }

    private void updateControls() {
        boolean ready = !busy && catalog != null;
        open.setEnabled(ready); search.setEnabled(ready); list.setEnabled(ready);
        boolean editing = ready && document != null;
        changeGold.setEnabled(editing); gold.setEnabled(editing && changeGold.isSelected());
        add.setEnabled(editing); amount.setEnabled(editing); remove.setEnabled(editing && !pending.isEmpty());
        apply.setEnabled(editing && (changeGold.isSelected() || !pending.isEmpty()));
    }

    private void error(String message) { JOptionPane.showMessageDialog(this, message, "修改器提示", JOptionPane.ERROR_MESSAGE); }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
                Font font = new Font("Microsoft YaHei", Font.PLAIN, 14);
                for (Object key : UIManager.getDefaults().keySet().toArray()) {
                    if (UIManager.get(key) instanceof Font) UIManager.put(key, font);
                }
                Path game = (args.length == 0 ? Path.of(".") : Path.of(args[0])).toRealPath();
                if (!Files.isDirectory(game.resolve("res/cardsfolder"))) throw new IllegalArgumentException("请把修改器放到 ForgeAdventure 游戏目录，再运行启动脚本。");
                new EditorMain(game).setVisible(true);
            } catch (Exception e) {
                e.printStackTrace(); JOptionPane.showMessageDialog(null, e.toString(), "启动失败", JOptionPane.ERROR_MESSAGE); System.exit(1);
            }
        });
    }
}

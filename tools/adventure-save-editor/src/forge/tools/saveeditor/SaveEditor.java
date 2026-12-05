package forge.tools.saveeditor;

import com.badlogic.gdx.utils.GdxNativesLoader;
import com.google.gson.*;
import forge.adventure.util.SaveFileData;
import forge.adventure.world.WorldSaveHeader;
import forge.deck.CardPool;
import java.io.*;
import java.nio.channels.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;

/** Offline edits: never loads the world or executes a game's save/load side effects. */
public final class SaveEditor {
    public static final int MAX_GOLD = 1_000_000_000;
    public static final int MAX_CARD_AMOUNT = 10_000;
    private static final long MAX_BYTES = 256L * 1024 * 1024;
    public record Addition(String request, int amount) { }

    public static final class Document implements AutoCloseable {
        public final Path path;
        public final String digest;
        final WorldSaveHeader header;
        final SaveFileData main;
        final SaveFileData player;
        final String[] cards;
        public final int gold;
        public final String playerName;
        private Document(Path path, String digest, WorldSaveHeader header, SaveFileData main, SaveFileData player) throws IOException, ClassNotFoundException {
            this.path = path; this.digest = digest; this.header = header; this.main = main; this.player = player;
            try (ObjectInputStream in = input(required(player, "gold"))) { gold = in.readInt(); }
            try (ObjectInputStream in = input(required(player, "name"))) { playerName = in.readUTF(); }
            try (ObjectInputStream in = input(required(player, "cards"))) {
                Object object = in.readObject();
                if (!(object instanceof String[])) throw new IOException("卡牌收藏格式不受支持。");
                cards = (String[]) object;
            }
            if (Arrays.stream(cards).anyMatch(Objects::isNull)) throw new IOException("卡牌收藏含无效记录。");
        }
        public String saveName() { return header.name; }
        public int cardRecords() { return cards.length; }
        public String[] cardLines() { return cards.clone(); }
        @Override public void close() { if (header.preview != null) header.dispose(); }
    }

    private static byte[] required(SaveFileData data, String key) throws IOException {
        byte[] bytes = data.get(key);
        if (bytes == null) throw new IOException("存档缺少字段：" + key);
        return bytes;
    }

    private static ObjectInputStream input(byte[] bytes) throws IOException {
        ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes));
        in.setObjectInputFilter(info -> {
            if (info.depth() > 30 || info.references() > 1_000_000 || info.arrayLength() > MAX_BYTES) return ObjectInputFilter.Status.REJECTED;
            Class<?> type = info.serialClass();
            if (type == null) return ObjectInputFilter.Status.UNDECIDED;
            while (type.isArray()) type = type.getComponentType();
            if (type.isPrimitive() || type == String.class || type == SaveFileData.class || type == WorldSaveHeader.class
                    || type == HashMap.class || type == Date.class || type == Map.Entry.class) return ObjectInputFilter.Status.ALLOWED;
            return ObjectInputFilter.Status.REJECTED;
        });
        return in;
    }

    public static Document open(Path file) throws IOException {
        Path path = file.toRealPath();
        if (!Files.isRegularFile(path) || Files.size(path) > MAX_BYTES) throw new IOException("不是可读取的冒险存档，或文件过大。");
        byte[] compressed = Files.readAllBytes(path);
        byte[] raw;
        try (InflaterInputStream in = new InflaterInputStream(new ByteArrayInputStream(compressed))) {
            raw = in.readNBytes((int) MAX_BYTES + 1);
            if (raw.length > MAX_BYTES) throw new IOException("解压后的存档过大。");
        }
        GdxNativesLoader.load();
        WorldSaveHeader header = null;
        try (ObjectInputStream in = input(raw)) {
            Object first = in.readObject();
            if (!(first instanceof WorldSaveHeader)) throw new IOException("不是 Forge 冒险存档。");
            header = (WorldSaveHeader) first;
            Object second = in.readObject();
            if (!(second instanceof SaveFileData)) throw new IOException("不支持的存档数据格式。");
            if (in.read() != -1) throw new IOException("存档末尾有未识别的数据。");
            SaveFileData main = (SaveFileData) second;
            SaveFileData player;
            try (ObjectInputStream sub = input(required(main, "player"))) {
                Object value = sub.readObject();
                if (!(value instanceof SaveFileData)) throw new IOException("玩家数据无效。");
                player = (SaveFileData) value;
            }
            return new Document(path, hash(compressed), header, main, player);
        } catch (IOException | ClassNotFoundException | RuntimeException e) {
            if (header != null && header.preview != null) header.dispose();
            throw new IOException("无法读取此存档；请确认是与本游戏包兼容的冒险存档。" + e.getMessage(), e);
        }
    }

    static byte[] serialize(Object object) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) { out.writeObject(object); }
        return bytes.toByteArray();
    }

    public static String hash(byte[] bytes) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    public static void requireGameClosed(Path game) throws IOException {
        String root = normalized(game.toRealPath().toString());
        if (System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) {
            requireWindowsGameClosed(root);
            return;
        }
        boolean running = ProcessHandle.allProcesses().filter(p -> p.pid() != ProcessHandle.current().pid()).anyMatch(p -> {
            String command = normalized(p.info().command().orElse(""));
            String line = normalized(p.info().commandLine().orElse(""));
            return command.equals(root + "/forge-adventure.exe") || command.startsWith(root + "/runtime/") || isForgeCommand(line);
        });
        if (running) throw new IOException("请先保存并关闭此目录中的游戏和其他修改器，再保存修改。");
    }

    private static String normalized(String text) { return text.replace('\\', '/').toLowerCase(Locale.ROOT); }

    private static boolean isForgeCommand(String line) {
        // Relative -cp/-jar launches do not expose the working directory. Refuse
        // other Forge Adventure launches too instead of guessing their save path.
        return line.contains("forge.app.main") || line.contains("forge-gui-mobile-dev-") || line.contains("forge.tools.saveeditor.editormain");
    }

    private static void requireWindowsGameClosed(String root) throws IOException {
        // Windows ProcessHandle.Info often omits commandLine/arguments even for
        // accessible Java processes. CIM supplies these for system-Java launches.
        String windows = System.getenv("SystemRoot");
        if (windows == null) throw new IOException("无法定位 Windows 进程查询组件，未保存修改。");
        Path powershell = Path.of(windows, "System32", "WindowsPowerShell", "v1.0", "powershell.exe");
        String script = "$ErrorActionPreference='Stop'; $ProgressPreference='SilentlyContinue'; [Console]::OutputEncoding=[Text.UTF8Encoding]::new($false); "
                + "ConvertTo-Json -Compress -InputObject @(Get-CimInstance Win32_Process -Filter "
                + "\"Name='java.exe' OR Name='javaw.exe' OR Name='forge-adventure.exe'\" "
                + "| Select-Object ProcessId,ExecutablePath,CommandLine)";
        String encoded = Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
        Process process = null;
        FutureTask<byte[]> reader = null;
        try {
            process = new ProcessBuilder(powershell.toString(), "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden", "-EncodedCommand", encoded)
                    .redirectError(ProcessBuilder.Redirect.DISCARD).start();
            InputStream output = process.getInputStream();
            reader = new FutureTask<>(() -> output.readNBytes(1024 * 1024 + 1));
            Thread reading = new Thread(reader, "forge-editor-process-query");
            reading.setDaemon(true);
            reading.start();
            if (!process.waitFor(10, TimeUnit.SECONDS)) throw new IOException("检查游戏进程超时，未保存修改，请稍后重试。");
            if (process.exitValue() != 0) throw new IOException("无法检查游戏进程，未保存修改。");
            byte[] response = reader.get(2, TimeUnit.SECONDS);
            if (response.length > 1024 * 1024) throw new IOException("进程查询结果过大，未保存修改。");
            JsonArray processes = JsonParser.parseString(new String(response, StandardCharsets.UTF_8).replace("\uFEFF", "")).getAsJsonArray();
            for (JsonElement element : processes) {
                JsonObject info = element.getAsJsonObject();
                if (info.get("ProcessId").getAsLong() == ProcessHandle.current().pid()) continue;
                String command = normalized(jsonString(info, "ExecutablePath"));
                String line = normalized(jsonString(info, "CommandLine"));
                if (command.equals(root + "/forge-adventure.exe") || command.startsWith(root + "/runtime/") || isForgeCommand(line))
                    throw new IOException("检测到游戏或其他冒险存档修改器正在运行，请关闭后再保存。");
                if (line.isBlank()) throw new IOException("无法确认某个 Java 进程是否正在使用存档，请先关闭其他 Java 程序后再保存。");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt(); throw new IOException("进程检查已中断，未保存修改。", e);
        } catch (JsonParseException | IllegalStateException | NullPointerException e) {
            throw new IOException("无法读取 Windows 进程状态，未保存修改。", e);
        } catch (ExecutionException | TimeoutException e) {
            throw new IOException("无法读取 Windows 进程查询结果，未保存修改。", e);
        } finally {
            if (process != null && process.isAlive()) {
                process.destroyForcibly();
                try { process.waitFor(2, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            }
            if (process != null) {
                try { process.getInputStream().close(); } catch (IOException ignored) { }
            }
            if (reader != null) reader.cancel(true);
        }
    }

    private static String jsonString(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value == null || value.isJsonNull() ? "" : value.getAsString();
    }

    public static Path apply(Document original, Integer gold, List<Addition> additions, CardCatalog catalog, Path game) throws IOException {
        requireGameClosed(game);
        if (gold != null && (gold < 0 || gold > MAX_GOLD)) throw new IOException("金币必须在 0 到 " + MAX_GOLD + " 之间。");
        if (gold == null && additions.isEmpty()) throw new IOException("没有待保存的修改。");
        if (additions.size() > 1000) throw new IOException("每次最多添加 1000 种卡牌。");
        long total = 0;
        try {
            for (var row : CardPool.processCardList(Arrays.asList(original.cards))) {
                if (row.getRight() < 0) throw new IOException("原存档的卡牌数量无效。");
                total += row.getRight();
            }
        } catch (NumberFormatException e) { throw new IOException("原存档的卡牌数量无法解析。", e); }
        List<String> updated = new ArrayList<>(Arrays.asList(original.cards));
        for (Addition addition : additions) {
            if (addition == null || catalog == null || !catalog.contains(addition.request())) throw new IOException("卡牌不在当前游戏支持的卡库中。");
            if (addition.amount() < 1 || addition.amount() > MAX_CARD_AMOUNT) throw new IOException("单项卡牌数量必须为 1 到 " + MAX_CARD_AMOUNT + "。");
            total += addition.amount();
            updated.add(addition.amount() + " " + addition.request());
        }
        if (total > Integer.MAX_VALUE) throw new IOException("卡牌总数量超出游戏可保存范围。");
        SaveFileData player = new SaveFileData(); player.putAll(original.player);
        if (gold != null) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (ObjectOutputStream out = new ObjectOutputStream(bytes)) { out.writeInt(gold); }
            player.put("gold", bytes.toByteArray());
        }
        if (!additions.isEmpty()) player.put("cards", serialize(updated.toArray(String[]::new)));
        SaveFileData main = new SaveFileData(); main.putAll(original.main);
        main.put("player", serialize(player));
        Path parent = original.path.getParent();
        Path lockPath = parent.resolve("." + original.path.getFileName() + ".editor.lock");
        try (FileChannel channel = FileChannel.open(lockPath, StandardOpenOption.CREATE, StandardOpenOption.WRITE)) {
            try (FileLock lock = channel.tryLock()) {
                if (lock == null) throw new IOException("另一修改器正在写入此存档。");
                return commit(original, main, player, game);
            } catch (OverlappingFileLockException e) { throw new IOException("此存档正在被另一修改操作占用。", e); }
        }
    }

    private static Path commit(Document original, SaveFileData main, SaveFileData player, Path game) throws IOException {
        byte[] before = Files.readAllBytes(original.path);
        if (!hash(before).equals(original.digest)) throw new IOException("存档在打开后已被其他程序修改，请重新打开。");
        Path temp = Files.createTempFile(original.path.getParent(), ".editor-", ".tmp");
        try {
            try (FileOutputStream file = new FileOutputStream(temp.toFile());
                 DeflaterOutputStream def = new DeflaterOutputStream(file);
                 ObjectOutputStream out = new ObjectOutputStream(def)) {
                out.writeObject(original.header);
                out.writeObject(main);
                out.flush(); def.finish(); file.getFD().sync();
            }
            try (Document check = open(temp)) {
                if (!equalData(main, check.main) || !equalData(player, check.player)
                        || !Objects.equals(original.header.name, check.header.name)
                        || !Objects.equals(original.header.saveDate, check.header.saveDate)
                        || original.header.preview.getWidth() != check.header.preview.getWidth()
                        || original.header.preview.getHeight() != check.header.preview.getHeight()
                        || !original.header.preview.getPixels().duplicate().clear().equals(check.header.preview.getPixels().duplicate().clear()))
                    throw new IOException("写入校验失败，原存档保持不变。");
            }
            Path backupDir = original.path.getParent().resolve(".editor-backups");
            Files.createDirectories(backupDir);
            String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
            Path backup = backupDir.resolve(original.path.getFileName() + "." + stamp + "-" + UUID.randomUUID().toString().substring(0, 8) + ".bak");
            Files.write(backup, before, StandardOpenOption.CREATE_NEW);
            if (!hash(Files.readAllBytes(backup)).equals(original.digest)) throw new IOException("备份校验失败，未替换原存档。");
            requireGameClosed(game);
            if (!hash(Files.readAllBytes(original.path)).equals(original.digest)) throw new IOException("存档发生变化，已取消保存，请重新打开。");
            // Same-directory atomic replacement: a failed write never exposes a partial save.
            Files.move(temp, original.path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            return backup;
        } finally { Files.deleteIfExists(temp); }
    }

    private static boolean equalData(SaveFileData a, SaveFileData b) {
        return a.keySet().equals(b.keySet()) && a.entrySet().stream().allMatch(e -> Arrays.equals(e.getValue(), b.get(e.getKey())));
    }
}

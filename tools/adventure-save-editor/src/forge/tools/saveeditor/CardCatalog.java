package forge.tools.saveeditor;

import forge.CardStorageReader;
import forge.StaticData;
import forge.card.CardDb;
import forge.item.PaperCard;
import forge.util.CardTranslation;
import forge.util.Lang;
import forge.util.Localizer;
import java.io.File;
import java.nio.file.Path;
import java.util.*;

/** Uses the installed game's actual card parser and print database. */
public final class CardCatalog {
    public record Card(String english, String chinese, String request) {
        @Override public String toString() { return chinese + "  /  " + english; }
    }
    private final List<Card> cards;
    private final Set<String> requests;

    public CardCatalog(Path game) {
        String languages = game.resolve("res/languages") + File.separator;
        Localizer.getInstance().initialize("zh-CN", languages);
        Lang.createInstance("zh-CN");
        CardTranslation.preloadTranslation("zh-CN", languages);
        StaticData data = new StaticData(new CardStorageReader(game.resolve("res/cardsfolder").toString(), null, false),
                null, game.resolve("res/editions").toString(), game.resolve("data/custom/editions").toString(),
                game.resolve("res/blockdata").toString(), "Latest Art All Editions", false, true);
        List<Card> loaded = new ArrayList<>();
        for (PaperCard card : data.getCommonCards().getUniqueCards()) {
            if (card.getRules() == null || card.getRules().isUnsupported()) continue;
            loaded.add(new Card(card.getName(), CardTranslation.getTranslatedName(card.getName()), CardDb.CardRequest.compose(card)));
        }
        loaded.sort(Comparator.comparing(Card::english, String.CASE_INSENSITIVE_ORDER));
        if (loaded.isEmpty()) throw new IllegalStateException("未能读取游戏卡库，请确认游戏资源完整。");
        cards = List.copyOf(loaded);
        requests = new HashSet<>();
        for (Card card : cards) requests.add(card.request());
    }

    public int size() { return cards.size(); }
    public boolean contains(String request) { return requests.contains(request); }
    public List<Card> search(String query, int limit) {
        String needle = query.trim().toLowerCase(Locale.ROOT);
        return cards.stream().filter(c -> c.english().toLowerCase(Locale.ROOT).contains(needle)
                || c.chinese().toLowerCase(Locale.ROOT).contains(needle)).limit(limit).toList();
    }
}

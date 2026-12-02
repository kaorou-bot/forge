package forge.token;

import com.google.common.collect.ArrayListMultimap;
import forge.card.CardEdition;
import forge.card.CardRarity;
import forge.card.CardRules;
import forge.item.IPaperCard;
import forge.item.PaperToken;
import java.util.List;
import java.util.Map;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

public class TokenViewerPreloadShould {
    @Test
    public void keepValidPrintingsWhenAnEditionReferencesAMissingScript() {
        CardEdition edition = mock(CardEdition.class);
        when(edition.getCode()).thenReturn("TEST");
        var entries = ArrayListMultimap.<String, CardEdition.EditionEntry>create();
        for (String id : List.of("missing_token", "angel")) {
            entries.put(id, new CardEdition.EditionEntry(id, null, CardRarity.Token, "Artist", null));
        }
        entries.put("angel", new CardEdition.EditionEntry("angel", "3", CardRarity.Token, "Artist", null));
        when(edition.getTokens()).thenReturn(entries);
        CardEdition.Collection sets = mock(CardEdition.Collection.class);
        when(sets.iterator()).thenAnswer(call -> List.of(edition).iterator());
        when(sets.get("TEST")).thenReturn(edition);
        CardRules angel = mock(CardRules.class);
        when(angel.getName()).thenReturn("Angel Token");
        TokenDb db = new TokenDb(Map.of("angel", angel), sets);
        db.preloadTokens();
        db.preloadTokens();
        assertThat(db.getAllTokens()).extracting(PaperToken::getCollectorNumber)
                .containsExactlyInAnyOrder(IPaperCard.NO_COLLECTOR_NUMBER, "3");
        assertThat(db.getToken("angel", "TEST").getName()).isEqualTo("Angel Token");
        assertThat(db.getToken("missing_token", "TEST")).isNull();
    }
}

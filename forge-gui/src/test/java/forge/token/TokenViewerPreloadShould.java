package forge.token;

import forge.card.CardEdition;
import forge.card.CardRules;
import forge.item.IPaperCard;
import forge.item.PaperToken;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class TokenViewerPreloadShould {
    @Test
    public void keepValidPrintingsWhenAnEditionReferencesAMissingScript() throws IOException {
        final Path directory = Files.createTempDirectory("forge-token-editions");
        final Path editionFile = directory.resolve("Test Edition.txt");
        try {
            Files.writeString(editionFile, """
                    [metadata]
                    Code=TEST
                    Name=Test Edition
                    Date=2026-01-01
                    Type=Other

                    [tokens]
                    missing_token @Artist
                    angel @Artist
                    3 angel @Artist
                    """);
            final CardEdition.Collection sets = new CardEdition.Collection(new CardEdition.Reader(directory.toFile()));
            final CardRules angel = CardRules.fromScript(List.of(
                    "Name:Angel Token", "ManaCost:no cost", "Types:Creature Angel", "PT:4/4"));
            final TokenDb db = new TokenDb(Map.of("angel", angel), sets);

            db.preloadTokens();
            db.preloadTokens();

            assertThat(db.getAllTokens()).extracting(PaperToken::getCollectorNumber)
                    .containsExactlyInAnyOrder(IPaperCard.NO_COLLECTOR_NUMBER, "3");
            assertThat(db.getToken("angel", "TEST").getName()).isEqualTo("Angel Token");
            assertThat(db.getToken("missing_token", "TEST")).isNull();
        } finally {
            Files.deleteIfExists(editionFile);
            Files.deleteIfExists(directory);
        }
    }
}

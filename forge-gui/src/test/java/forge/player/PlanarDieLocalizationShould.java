package forge.player;

import forge.game.PlanarDice;
import forge.game.spellability.TargetRestrictions;
import forge.util.CardTranslation;
import forge.util.ITranslatable;
import forge.util.Lang;
import forge.util.Localizer;
import forge.util.PlanarDieText;
import org.testng.annotations.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.testng.Assert.*;

public class PlanarDieLocalizationShould {
    private static void language(String locale) {
        Path directory = Path.of("res", "languages");
        if (!Files.isDirectory(directory)) {
            directory = Path.of("forge-gui").resolve(directory);
        }
        assertTrue(Files.isRegularFile(directory.resolve(locale + ".properties")),
                "Missing test language resources: " + directory.toAbsolutePath());
        String languagesDirectory = directory.toAbsolutePath().toString();
        Localizer.getInstance().setLanguage(locale, languagesDirectory);
        CardTranslation.preloadTranslation(locale, languagesDirectory);
    }

    @Test
    public void translateTheCommandCardRollAndChaosTargetsWithoutChangingIdentifiers() {
        final ITranslatable die = () -> "Planar Dice";
        try {
            Lang.createInstance("zh-CN");
            language("zh-CN");
            assertEquals(CardTranslation.getTranslatedName(die), "时空骰");
            assertEquals(CardTranslation.translateSingleDescriptionText("{X}: " + PlanarDieText.ROLL, die),
                    "{X}: 掷时空骰。X 为你本回合先前执行过此动作的次数。");
            assertTrue(CardTranslation.translateSingleDescriptionText(PlanarDieText.WALK, die).endsWith("时空换境。"));
            assertEquals(PlanarDice.Blank.getDisplayName(), "空白");
            assertEquals(PlanarDice.Chaos.getDisplayName(), "混沌");
            assertEquals(PlanarDice.Planeswalk.getDisplayName(), "时空换境");
            assertSame(PlanarDice.smartValueOf("Planeswalk"), PlanarDice.Planeswalk);
            assertEquals(PlanarDice.Planeswalk.toString(), "Planeswalk");
            String prompt = "Select target creature that isn't enchanted";
            TargetRestrictions original = new TargetRestrictions(Map.of("ValidTgts", "Creature.!enchanted", "TgtPrompt", prompt));
            TargetRestrictions copy = new TargetRestrictions(original);
            assertEquals(copy.getVTSelection(), "选择一个未被结附的目标生物");
            language("en-US");
            assertEquals(copy.getVTSelection(), prompt);
            assertEquals(PlanarDice.Chaos.getDisplayName(), "Chaos");
            assertEquals(CardTranslation.getTranslatedName(die), "Planar Dice");
        } finally {
            language("en-US");
            Lang.createInstance("en-US");
        }
    }
}

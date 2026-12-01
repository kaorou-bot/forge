package forge.localinstance.achievements.rogue;

import forge.game.Game;
import forge.game.player.Player;
import forge.localinstance.achievements.Achievement;

public class Speedrunner extends Achievement {
    public Speedrunner() {
        super("Speedrunner", forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.Speedrunner.name", "Speedrunner"),
              forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.Speedrunner.goal", "Win a Rogue Commander run in under 20 minutes"),
              forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.Speedrunner.flavor", "No time to loot."), 0);
    }

    @Override
    protected int evaluate(Player player, Game game) {
        return 0; // Not used; evaluated via evaluateRunAchievements()
    }

    @Override
    protected String getNoun() {
        return null;
    }

    @Override
    public String getSubTitle(boolean includeTimestamp) {
        if (includeTimestamp) {
            String formattedTimestamp = getFormattedTimestamp();
            if (formattedTimestamp != null) {
                return forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.earned", "Earned ") + formattedTimestamp;
            }
        }
        return null;
    }
}

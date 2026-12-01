package forge.localinstance.achievements.rogue;

import forge.game.Game;
import forge.game.player.Player;
import forge.localinstance.achievements.Achievement;

public class PlaneboundSlayer extends Achievement {
    public PlaneboundSlayer() {
        super("PlaneboundSlayer", forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.PlaneboundSlayer.name", "Planebound Slayer"),
              forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.PlaneboundSlayer.goal", "Defeat every Planebound at least once"),
              forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.PlaneboundSlayer.flavor", "Every Planebound knows your name."), 0);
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

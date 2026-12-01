package forge.localinstance.achievements.rogue;

import forge.game.Game;
import forge.game.player.Player;
import forge.localinstance.achievements.Achievement;

public class LifeAbundance extends Achievement {
    public LifeAbundance() {
        super("LifeAbundance", forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.LifeAbundance.name", "Life Abundant"),
              forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.LifeAbundance.goal", "Finish a Rogue Commander match with 50 or more life"),
              forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.LifeAbundance.flavor", "Overflowing with vitality."), 0);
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

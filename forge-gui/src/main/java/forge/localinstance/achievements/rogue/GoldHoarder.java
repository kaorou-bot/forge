package forge.localinstance.achievements.rogue;

import forge.game.Game;
import forge.game.player.Player;
import forge.localinstance.achievements.Achievement;

public class GoldHoarder extends Achievement {
    public GoldHoarder() {
        super("GoldHoarder", forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.GoldHoarder.name", "Gold Hoarder"),
              forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.GoldHoarder.goal", "Have 15 or more Gold during a Rogue Commander run"),
              forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.GoldHoarder.flavor", "Fortune favors the bold."), 0);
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

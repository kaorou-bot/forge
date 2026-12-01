package forge.localinstance.achievements.rogue;

import forge.game.Game;
import forge.game.player.Player;
import forge.localinstance.achievements.Achievement;

public class Carrier extends Achievement {
    public Carrier() {
        super("Carrier", forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.Carrier.name", "Carrier"),
              forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.Carrier.goal", "Win a Rogue Commander run with 4 or more Carry Cards"),
              forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.Carrier.flavor", "Packed for every contingency."), 0);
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

package forge.localinstance.achievements.rogue;

import forge.game.Game;
import forge.game.player.Player;
import forge.localinstance.achievements.Achievement;

public class Gifted extends Achievement {
    public Gifted() {
        super("Gifted", forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.Gifted.name", "Gifted"),
              forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.Gifted.goal", "Win a Rogue Commander run with 3 or more active Traits"),
              forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.Gifted.flavor", "Power leaves its mark."), 0);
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

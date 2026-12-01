package forge.localinstance.achievements.rogue;

import forge.game.Game;
import forge.game.player.Player;
import forge.localinstance.achievements.Achievement;

public class LegendaryArmy extends Achievement {
    public LegendaryArmy() {
        super("LegendaryArmy", forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.LegendaryArmy.name", "Legendary Army"),
              forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.LegendaryArmy.goal", "Have more than 20 legendary permanents in your Rogue deck"),
              forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.LegendaryArmy.flavor", "Legends answer the call."), 0);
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

package forge.localinstance.achievements.rogue;

import forge.game.Game;
import forge.game.player.Player;
import forge.localinstance.achievements.Achievement;

public class BazaarFullyUpgraded extends Achievement {
    public BazaarFullyUpgraded() {
        super("BazaarFullyUpgraded", forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.BazaarFullyUpgraded.name", "Bazaar"),
              forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.BazaarFullyUpgraded.goal", "Upgrade Bazaar to its highest level"),
              forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.BazaarFullyUpgraded.flavor", "Gonti saves the strangest shelf for you."), 0);
    }

    @Override
    protected int evaluate(Player player, Game game) {
        return 0; // Not used; evaluated via evaluateUpgradeAchievements()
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

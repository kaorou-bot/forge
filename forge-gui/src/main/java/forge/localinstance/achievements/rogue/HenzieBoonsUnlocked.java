package forge.localinstance.achievements.rogue;

import forge.game.Game;
import forge.game.player.Player;
import forge.localinstance.achievements.Achievement;

public class HenzieBoonsUnlocked extends Achievement {
    public HenzieBoonsUnlocked() {
        super("HenzieBoonsUnlocked", forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.HenzieBoonsUnlocked.name", "Henzie"),
              forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.HenzieBoonsUnlocked.goal", "Unlock Henzie's run-start boons"),
              forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.HenzieBoonsUnlocked.flavor", "The contract is signed."), 0);
        setHidden(true);
    }

    @Override
    protected int evaluate(Player player, Game game) {
        return 0; // Not used; evaluated via evaluateNpcBoonUnlockAchievements()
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

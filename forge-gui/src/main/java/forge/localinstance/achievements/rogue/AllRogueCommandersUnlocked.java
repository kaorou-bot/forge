package forge.localinstance.achievements.rogue;

import forge.game.Game;
import forge.game.player.Player;
import forge.localinstance.achievements.Achievement;

public class AllRogueCommandersUnlocked extends Achievement {
    public AllRogueCommandersUnlocked() {
        super("AllRogueCommandersUnlocked", forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.AllRogueCommandersUnlocked.name", "Full Party"),
              forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.AllRogueCommandersUnlocked.goal", "Unlock all Rogue Commanders"),
              forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.AllRogueCommandersUnlocked.flavor", "Every legend answers the call."), 0);
    }

    @Override
    protected int evaluate(Player player, Game game) {
        return 0; // Not used; evaluated via evaluateCommanderUnlockAchievements()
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

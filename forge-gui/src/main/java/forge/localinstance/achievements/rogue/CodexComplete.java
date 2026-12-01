package forge.localinstance.achievements.rogue;

import forge.game.Game;
import forge.game.player.Player;
import forge.localinstance.achievements.Achievement;

public class CodexComplete extends Achievement {
    public CodexComplete() {
        super("CodexComplete", forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.CodexComplete.name", "Codex"),
              forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.CodexComplete.goal", "Complete the Codex"),
              forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.CodexComplete.flavor", "All records have been uncovered."), 0);
    }

    @Override
    protected int evaluate(Player player, Game game) {
        return 0; // Not used; evaluated via evaluateCodexAchievements()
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

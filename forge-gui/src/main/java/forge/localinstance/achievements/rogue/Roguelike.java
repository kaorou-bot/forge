package forge.localinstance.achievements.rogue;

import forge.game.Game;
import forge.game.player.Player;
import forge.localinstance.achievements.Achievement;

public class Roguelike extends Achievement {
    public Roguelike() {
        super("Roguelike", forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.Roguelike.name", "Roguelike"),
              forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.Roguelike.goal", "Win a Rogue Commander run without active Aetherworks"),
              forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.ach.Roguelike.flavor", "No echoes. No shortcuts."), 0);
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

package forge.util;

/** Display text for the synthetic command-zone card, which has no printed Oracle entry. */
public final class PlanarDieText {
    public static final String NAME = "Planar Dice";
    public static final String ROLL = "Roll the planar dice. X is equal to the number of times you have previously taken this action this turn.";
    public static final String WALK = "Whenever you roll the Planeswalker symbol on the planar die, planeswalk.";

    private PlanarDieText() {}

    static String description(String text) {
        // The ability picker includes its cost prefix; the stack can request the bare description.
        if (text.endsWith(ROLL)) {
            return text.substring(0, text.length() - ROLL.length())
                    + Localizer.getInstance().getLocalizedMetadata("lblPlanarDieRoll", ROLL);
        }
        return WALK.equals(text) ? Localizer.getInstance().getLocalizedMetadata("lblPlanarDieWalk", WALK) : text;
    }
}

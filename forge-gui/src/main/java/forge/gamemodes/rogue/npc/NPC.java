package forge.gamemodes.rogue.npc;

import forge.util.CardTranslation;

/**
 * Registry of all NPCs in Rogue Commander mode.
 * Holds identity data shared across encounters, boons, and events.
 */
public enum NPC {

    GONTI("gonti", "Gonti, Lord of Luxury", 121),
    HENZIE("henzie", "Henzie \"Toolbox\" Torre", 59),
    NARSET("narset", "Narset, Planeshard Collector", 11),
    TEFERI("teferi", "Teferi, Master of Time", 65),
    TYVAR("tyvar", "Tyvar Kell", 14);

    public final String id;
    public final String name;
    public final int avatarIndex;



    public String getDisplayName() {
        return forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.npc." + id, CardTranslation.getTranslatedName(name));
    }

    NPC(String id, String name, int avatarIndex) {
        this.id = id;
        this.name = name;
        this.avatarIndex = avatarIndex;
    }
}

package forge.gamemodes.rogue.path;

/**
 * Represents a Sanctum node in a Rogue Commander path.
 * Sanctums allow the player to heal life, craft a carry item, or gain removal credits.
 */
public class NodeSanctum extends RoguePathNode {

    private final int healAmount;

    public NodeSanctum() {
        super();
        this.healAmount = 5;
    }

    // Getters and Setters
    public int getHealAmount() {
        return healAmount;
    }

    @Override
    public boolean isSideNode() {
        return true;
    }

    @Override
    public NodeType getType() {
        return NodeType.SANCTUM;
    }

    @Override
    public String toString() {
        return String.format(forge.util.Localizer.getInstance().getLocalizedMetadata("rogue.node.sanctum", "Sanctum (Heal %d, Cook random Food, or gain 3 Removal Credits)"), healAmount);
    }
}

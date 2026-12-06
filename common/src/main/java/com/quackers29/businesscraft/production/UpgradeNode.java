package com.quackers29.businesscraft.production;

import com.quackers29.businesscraft.data.parsers.Effect;
import com.quackers29.businesscraft.data.parsers.DataParser.ResourceAmount;
import java.util.List;

public class UpgradeNode {
    private static final String STORAGE_CAP_PREFIX = "storage_cap_";

    private final String id;
    private final String category;
    private final String displayName;
    private final List<String> prereqNodes;
    private final String description;
    private final List<Effect> effects;

    // Requirements from upgrade_requirements.csv
    private float researchMinutes = 0;
    private List<ResourceAmount> costs = null;
    private final RepeatSpec repeat;

    public UpgradeNode(String id, String category, String displayName, RepeatSpec repeat, List<String> prereqNodes,
            String description, List<Effect> effects) {
        this.id = id;
        this.category = category;
        this.displayName = displayName;
        this.prereqNodes = prereqNodes;
        this.description = description;
        this.effects = effects;
        this.repeat = repeat;
    }

    public void setRequirements(float researchMinutes, List<ResourceAmount> costs) {
        this.researchMinutes = researchMinutes;
        this.costs = costs;
    }

    public String getId() {
        return id;
    }

    public String getCategory() {
        return category;
    }

    public String getDisplayName() {
        return displayName;
    }

    public boolean isRepeatable() {
        return repeat.maxRepeats() == -1 || repeat.maxRepeats() > 1;
    }

    public int getMaxRepeats() {
        return repeat.maxRepeats();
    }

    public float getCostMultiplier() {
        return repeat.costMultiplier();
    }

    public float getBenefitMultiplier() {
        return repeat.benefitMultiplier();
    }

    /** Prefix of a biome requirement in {@code prereq_nodes}: {@code biome:<biome id or #tag>}. */
    public static final String BIOME_PREREQ = "biome:";

    /** True for a {@code biome:} requirement. */
    public static boolean isBiomePrereq(String prerequisite) {
        return prerequisite != null && prerequisite.startsWith(BIOME_PREREQ);
    }

    /** Whether a town in {@code biomeId} meets a {@code biome:<id or #tag>} requirement. */
    public static boolean biomeAllows(String prerequisite, String biomeId) {
        String wanted = prerequisite.substring(BIOME_PREREQ.length());
        if (biomeId == null || wanted.isEmpty()) {
            return false;
        }
        return wanted.startsWith("#") ? com.quackers29.businesscraft.world.BiomeRegistry.isInTag(biomeId, wanted)
                : wanted.equals(biomeId);
    }

    public List<String> getPrereqNodes() {
        return prereqNodes;
    }

    public String getDescription() {
        return description;
    }

    public List<Effect> getEffects() {
        return effects;
    }

    public float getResearchMinutes() {
        return researchMinutes;
    }

    public List<ResourceAmount> getCosts() {
        return costs;
    }

    /**
     * Calculates the value of an effect at a specific level.
     * Centralizes logic to ensure UI and Server consistency.
     */
    public float calculateEffectValue(Effect effect, int level) {
        if (level <= 0)
            return 0f;

        // An unlock or grant (value 1) turns a recipe or node on.
        // Repeating the research must not turn that 1 into benefit^(level-1),
        // which is what made the unlocked recipe run faster every level.
        if (effect.isUnlock()) {
            return effect.getValue();
        }

        // A recipe factor compounds: every level multiplies by it again (0.9, 0.81, ...)
        if (effect.isRecipeFactor()) {
            return (float) Math.pow(effect.getValue(), level);
        }

        // Exponential/Compound: Base * Mult^(Level - 1)
        // Level 1: Mult^0 = 1.0 -> Base Value
        // Level 2: Mult^1 = 1.1 -> Base * 1.1 etc.
        float benefitMultiplier = repeat.benefitMultiplier();
        boolean useExponentialBenefit = Math.abs(benefitMultiplier - 1.0f) > 0.0001f;

        if (useExponentialBenefit && effect.getTarget().startsWith(STORAGE_CAP_PREFIX)) {
            // Storage is built, not replaced: every level adds its own capacity on top of the
            // earlier ones. Base 4000, Mult 1.2: 4000, then 4000 + 4800, and so on.
            float total = 0f;
            float perLevel = effect.getValue();
            for (int i = 0; i < level; i++) {
                total += perLevel;
                perLevel *= benefitMultiplier;
            }
            return total;
        }

        if (useExponentialBenefit) {
            // User requested explicit sequence: 2, 4, 8 for Base 2, Mult 2.
            // This corresponds to Base * Mult^(Level - 1).
            // Current Level replaces previous level's effect value.
            return effect.getValue() * (float) Math.pow(benefitMultiplier, level - 1);
        } else {
            // Linear: Base * Level (Accumulation)
            // e.g. Base 10.
            // L1: 10
            // L2: 20
            // L3: 30
            return effect.getValue() * level;
        }
    }
}

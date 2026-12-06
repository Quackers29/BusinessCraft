package com.quackers29.businesscraft.production;

import com.quackers29.businesscraft.data.parsers.Condition;
import com.quackers29.businesscraft.data.parsers.DataParser.ResourceAmount;
import java.util.List;

public class ProductionRecipe {
    private final String id;
    private final String displayName;
    private final float baseCycleTimeMinutes;
    private final List<ResourceAmount> inputs;
    private final List<ResourceAmount> outputs;
    private final List<Condition> conditions;
    private final String group;
    private final int maxBatches;

    public ProductionRecipe(String id, String displayName, float baseCycleTimeMinutes,
            List<ResourceAmount> inputs, List<ResourceAmount> outputs,
            List<Condition> conditions) {
        this(id, displayName, baseCycleTimeMinutes, inputs, outputs, conditions, "");
    }

    public ProductionRecipe(String id, String displayName, float baseCycleTimeMinutes,
            List<ResourceAmount> inputs, List<ResourceAmount> outputs,
            List<Condition> conditions, String group) {
        this(id, displayName, baseCycleTimeMinutes, inputs, outputs, conditions, group, 1);
    }

    public ProductionRecipe(String id, String displayName, float baseCycleTimeMinutes,
            List<ResourceAmount> inputs, List<ResourceAmount> outputs,
            List<Condition> conditions, String group, int maxBatches) {
        this.maxBatches = Math.max(1, maxBatches);
        this.group = group == null ? "" : group;
        this.id = id;
        this.displayName = displayName;
        this.baseCycleTimeMinutes = baseCycleTimeMinutes;
        this.inputs = inputs;
        this.outputs = outputs;
        this.conditions = conditions;
    }

    /** The recipe's group from {@code productions.csv} ({@code farming}, {@code upkeep}, ...); may be empty. */
    public String getGroup() {
        return group;
    }

    /**
     * Most batches one cycle may run ({@code max_batches}, default 1). Above 1 the recipe is batchable: each
     * step the town's labour allocator picks how many batches it can pay for.
     */
    public int getMaxBatches() {
        return maxBatches;
    }

    /** Whether the labour allocator chooses this recipe's batches. */
    public boolean isBatchable() {
        return maxBatches > 1;
    }

    public String getId() {
        return id;
    }

    public String getDisplayName() {
        return displayName;
    }

    public float getBaseCycleTimeMinutes() {
        return baseCycleTimeMinutes;
    }

    public List<ResourceAmount> getInputs() {
        return inputs;
    }

    public List<ResourceAmount> getOutputs() {
        return outputs;
    }

    public List<Condition> getConditions() {
        return conditions;
    }
}

package com.quackers29.businesscraft.town.components;


import com.quackers29.businesscraft.config.ConfigLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.quackers29.businesscraft.debug.DebugConfig;

public class TownEconomyComponent implements TownComponent {
    private static final Logger LOGGER = LoggerFactory.getLogger(TownEconomyComponent.class);
    private final TownResources resources = new TownResources();
    private int population;

    public void addResource(String resourceId, long count) {
        resources.addResource(resourceId, count);
    }

    public long getResourceCount(String resourceId) {
        return resources.getResourceCount(resourceId);
    }

    /**
     * Remove population from the town
     *
     * @param amount The amount of population to remove
     */
    public void removePopulation(int amount) {
        if (population >= amount) {
            population -= amount;
        }
    }

    /**
     * Set the population of the town directly
     *
     * @param amount The new population value
     */
    public void setPopulation(int amount) {
        if (amount >= 0) {
            population = amount;
            DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS, "Population set to {}", population);
        }
    }

    @Override
    public void tick() {
        // Can implement daily economic updates later
    }

    /** Sets the stored population as it was saved. */
    public void restorePopulation(int stored) {
        population = stored;
    }

    // Getters
    public long getPopulation() {
        return population;
    }

    /**
     * Get all resources in the town
     *
     * @return The town's resources
     */
    public TownResources getResources() {
        return resources;
    }
}

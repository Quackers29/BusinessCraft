package com.quackers29.businesscraft.town.viewmodel;

import com.quackers29.businesscraft.mc.McIds;
import com.quackers29.businesscraft.core.ResourceId;
import com.quackers29.businesscraft.economy.ResourceRegistry;
import com.quackers29.businesscraft.town.service.TownStockService;

import com.quackers29.businesscraft.town.Town;

import java.util.HashMap;
import java.util.Map;

/**
 * SERVER-SIDE ONLY class that builds TownResourceViewModel objects.
 * 
 * This class contains ALL the business logic for calculating resource
 * statistics,
 * production rates, capacity utilization, and status indicators.
 * 
 * The client NEVER uses this class - it only receives the resulting view-model.
 * This implements the server-authoritative "View-Model" pattern.
 */
public class TownResourceViewModelBuilder {
    /** One in-game day of real time. */
    private static final float SHORTAGE_MINUTES = 20f;
    /** Net units per minute below this are float noise, not a surplus or a decline. */
    private static final float FLOW_EPSILON = 1.0e-4f;

    /**
     * Builds a complete resource view-model for the client.
     * Contains ALL calculations and formatting logic - client performs ZERO math.
     * 
     * @param town The town to generate view-model for
     * @return Complete view-model ready for client display
     */
    public static TownResourceViewModel buildResourceViewModel(Town town) {
        if (town == null) {
            return createEmptyViewModel();
        }

        Map<ResourceId, TownResourceViewModel.ResourceDisplayInfo> displayData = new HashMap<>();
        Map<String, Long> resources = town.getAllResources();

        int shortageCount = 0;
        int fullCapacityCount = 0;

        // FIRST: Process Work Units as a special resource (not in regular resources map)
        long workUnits = town.getWorkUnits();
        long workUnitCap = town.getWorkUnitCap();
        if (workUnits > 0 || workUnitCap > 0) {
            displayData.put(ResourceId.AIR, createWorkUnitsDisplayInfo(
                    (int) workUnits, (int) workUnitCap, town));
            // Note: Work units don't contribute to shortage/fullCapacity counts
        }

        // Process each regular resource (ALL CALCULATIONS HAPPEN HERE)
        for (Map.Entry<String, Long> entry : resources.entrySet()) {
            String resourceId = entry.getKey();
            long currentAmount = entry.getValue();

            ResourceId item = TownStockService.itemIdFor(resourceId);
            com.quackers29.businesscraft.economy.ResourceType type = ResourceRegistry.get(resourceId);
            if (type == null || item == null)
                continue;

            // SERVER-SIDE CALCULATIONS (client never sees these)
            float prodPerMinute = town.getProduction().getProductionRate(resourceId);
            float consPerMinute = town.getProduction().getConsumptionRate(resourceId);
            float capacity = town.getStorageCap(resourceId);
            long inTransitAmount = town.getInTransitResourceCount(resourceId);

            // FORMAT ALL VALUES AS DISPLAY STRINGS (client receives these ready-to-display)
            String displayName = type.getDisplayName();
            String currentAmountStr = formatAmount(currentAmount);
            String productionRateStr = formatProductionRate(prodPerMinute);
            String consumptionRateStr = formatConsumptionRate(consPerMinute);
            String capacityStr = formatCapacity(capacity);
            String capacityPercentageStr = formatCapacityPercentage((int) currentAmount, (int) capacity);
            String inTransitStr = formatInTransit((float) inTransitAmount);

            // CALCULATE STATUS INDICATORS (server-side business logic)
            boolean isShortage = isResourceShortage((int) currentAmount, consPerMinute, prodPerMinute);
            boolean isCapacityFull = isCapacityFull((int) currentAmount, (int) capacity);
            String statusIndicator = calculateStatusIndicator(prodPerMinute, consPerMinute, isShortage, isCapacityFull);

            // Track overall statistics
            if (isShortage)
                shortageCount++;
            if (isCapacityFull)
                fullCapacityCount++;

            // CALCULATE ACTIVE EFFECTS (server-side business logic)
            java.util.List<String> activeEffects = calculateActiveEffects(town, resourceId);

            // Create display info (all calculations complete)
            TownResourceViewModel.ResourceDisplayInfo displayInfo = new TownResourceViewModel.ResourceDisplayInfo(
                    displayName, currentAmountStr, currentAmount, productionRateStr, consumptionRateStr,
                    capacityStr, capacityPercentageStr, inTransitStr, statusIndicator,
                    isShortage, isCapacityFull,
                    activeEffects);

            displayData.put(item, displayInfo);
        }

        // Calculate overall town status (SERVER-SIDE BUSINESS LOGIC)
        String totalResourcesDisplay = formatTotalResources(resources.size());
        String overallStatus = calculateOverallStatus(shortageCount, fullCapacityCount, resources.size());
        String economicTrend = calculateEconomicTrend(town);

        // FIX: Include overview stats in view-model to avoid ContainerData issues
        long population = town.getPopulation();
        long touristCount = town.getTouristCount();
        long maxTourists = town.getMaxTourists();

        return new TownResourceViewModel(displayData, totalResourcesDisplay, overallStatus, economicTrend,
                population, touristCount, maxTourists);
    }

    // ===== PRIVATE HELPER METHODS (SERVER-SIDE CALCULATIONS) =====

    private static TownResourceViewModel createEmptyViewModel() {
        return new TownResourceViewModel(
                new HashMap<>(),
                "No Resources",
                "No Data",
                "Unknown",
                0, // population
                0, // touristCount
                0  // maxTourists
        );
    }

    /**
     * Creates display info for Work Units (special resource not stored in regular resources map)
     */
    private static TownResourceViewModel.ResourceDisplayInfo createWorkUnitsDisplayInfo(
            int workUnits, int workUnitCap, Town town) {
        
        // Work units are a special resource - get production/consumption rates
        float prodPerMinute = town.getProduction().getProductionRate("wu");
        float consPerMinute = town.getProduction().getConsumptionRate("wu");
        
        // Format display strings
        String displayName = "Work Units";
        String currentAmountStr = formatAmount(workUnits);
        String productionRateStr = formatProductionRate(prodPerMinute);
        String consumptionRateStr = formatConsumptionRate(consPerMinute);
        String capacityStr = formatCapacity(workUnitCap);
        String capacityPercentageStr = formatCapacityPercentage(workUnits, workUnitCap);
        String inTransitStr = ""; // Work units don't have in-transit
        
        // Calculate status
        boolean isShortage = isResourceShortage(workUnits, consPerMinute, prodPerMinute);
        boolean isCapacityFull = isCapacityFull(workUnits, workUnitCap);
        String statusIndicator = calculateStatusIndicator(prodPerMinute, consPerMinute, isShortage, isCapacityFull);
        
        // Work units typically don't have upgrade effects displayed separately
        java.util.List<String> activeEffects = new java.util.ArrayList<>();
        
        return new TownResourceViewModel.ResourceDisplayInfo(
                displayName, currentAmountStr, workUnits, productionRateStr, consumptionRateStr,
                capacityStr, capacityPercentageStr, inTransitStr, statusIndicator,
                isShortage, isCapacityFull, activeEffects);
    }

    private static String formatAmount(long amount) {
        if (amount >= 1000) {
            return String.format("%.1fK", amount / 1000.0f);
        }
        return String.valueOf(amount);
    }

    private static String formatProductionRate(float prodPerMinute) {
        if (prodPerMinute <= 0) {
            return "No Production";
        }
        return "+" + ViewModelText.amount(prodPerMinute) + "/min";
    }

    private static String formatConsumptionRate(float consPerMinute) {
        if (consPerMinute <= 0) {
            return "No Consumption";
        }
        return "-" + ViewModelText.amount(consPerMinute) + "/min";
    }

    private static String formatCapacity(float capacity) {
        if (capacity <= 0 || capacity >= Float.MAX_VALUE / 2) {
            return "Unlimited";
        }
        if (capacity >= 1000) {
            return String.format("%.1fK", capacity / 1000.0f);
        }
        return String.format("%.0f", capacity);
    }

    private static String formatCapacityPercentage(int current, float capacity) {
        if (capacity <= 0 || capacity >= Float.MAX_VALUE / 2) {
            return "";
        }
        float percentage = (current / capacity) * 100f;
        if (percentage >= 100f) {
            return "Full";
        }
        return String.format("%.0f%%", percentage);
    }

    private static String formatInTransit(float inTransit) {
        if (inTransit <= 0) {
            return "";
        }
        if (inTransit < 1.0f) {
            return String.format("+%.1f Incoming", inTransit);
        }
        return String.format("+%.0f Incoming", inTransit);
    }

    private static boolean isResourceShortage(int current, float consumption, float production) {
        // Business logic: shortage if the stock lasts less than an in-game day
        // and consumption exceeds production
        if (consumption <= 0)
            return false;

        float minutesRemaining = current / consumption;
        boolean consumptionExceedsProduction = consumption > production;

        return minutesRemaining < SHORTAGE_MINUTES && consumptionExceedsProduction;
    }

    private static boolean isCapacityFull(int current, float capacity) {
        if (capacity <= 0 || capacity >= Float.MAX_VALUE / 2)
            return false;

        float utilizationPercentage = (current / capacity) * 100f;
        return utilizationPercentage >= 90f; // Consider 90%+ as "full"
    }

    private static String calculateStatusIndicator(float production, float consumption,
            boolean isShortage, boolean isCapacityFull) {
        if (isShortage) {
            return "Shortage";
        }
        if (isCapacityFull) {
            return "Full";
        }

        float netFlow = production - consumption;
        if (netFlow > FLOW_EPSILON) {
            return "Surplus";
        } else if (netFlow < -FLOW_EPSILON) {
            return "Declining";
        } else {
            return "Balanced";
        }
    }

    private static String formatTotalResources(int resourceCount) {
        if (resourceCount == 0) {
            return "No Resources";
        } else if (resourceCount == 1) {
            return "1 Resource Type";
        } else {
            return resourceCount + " Resource Types";
        }
    }

    private static String calculateOverallStatus(int shortageCount, int fullCapacityCount, int totalResources) {
        if (totalResources == 0) {
            return "No Economy";
        }

        float shortagePercentage = (float) shortageCount / totalResources;
        float fullPercentage = (float) fullCapacityCount / totalResources;

        if (shortagePercentage > 0.3f) {
            return "Resource Crisis";
        } else if (shortagePercentage > 0.1f) {
            return "Economic Stress";
        } else if (fullPercentage > 0.5f) {
            return "Storage Full";
        } else {
            return "Healthy Economy";
        }
    }

    private static String calculateEconomicTrend(Town town) {
        // This could be enhanced with historical data analysis
        // For now, provide a basic trend based on current production vs consumption

        Map<String, Long> resources = town.getAllResources();
        if (resources.isEmpty()) {
            return "Unknown";
        }

        int positiveTrend = 0;
        int negativeTrend = 0;

        for (String resourceId : resources.keySet()) {
            if (ResourceRegistry.get(resourceId) == null)
                continue;

            float netFlow = town.getProduction().getProductionRate(resourceId)
                    - town.getProduction().getConsumptionRate(resourceId);
            if (netFlow > FLOW_EPSILON) {
                positiveTrend++;
            } else if (netFlow < -FLOW_EPSILON) {
                negativeTrend++;
            }
        }

        if (positiveTrend > negativeTrend * 1.5) {
            return "Growing";
        } else if (negativeTrend > positiveTrend * 1.5) {
            return "Declining";
        } else {
            return "Stable";
        }
    }

    private static java.util.List<String> calculateActiveEffects(Town town, String resourceId) {
        java.util.List<String> effects = new java.util.ArrayList<>();

        java.util.Set<String> unlockedNodes = town.getUpgrades().getUnlockedNodes();
        if (unlockedNodes == null || unlockedNodes.isEmpty()) {
            return effects;
        }

        for (String nodeId : unlockedNodes) {
            com.quackers29.businesscraft.production.UpgradeNode node = com.quackers29.businesscraft.production.UpgradeRegistry
                    .get(nodeId);
            if (node == null)
                continue;

            int lvl = town.getUpgradeLevel(nodeId);

            for (com.quackers29.businesscraft.data.parsers.Effect eff : node.getEffects()) {
                boolean matches = false;
                String type = "";
                String target = eff.getTarget();

                if (target.equals("storage_cap_all")) {
                    matches = true;
                    type = "Cap";
                } else if (target.equals("storage_cap_" + resourceId)) {
                    matches = true;
                    type = "Cap";
                } else {
                    // Check if this upgrade affects production of this item
                    // This mimic the conservative check from client but can be more accurate here
                    // if needed
                }

                if (matches) {
                    float val = node.calculateEffectValue(eff, lvl);
                    String valStr;
                    if (type.equals("Speed")) {
                        valStr = String.format("%+.0f%%", val * 100);
                    } else {
                        if (val == (long) val) {
                            valStr = String.format("%+d", (long) val);
                        } else {
                            valStr = String.format("%+.1f", val);
                        }
                    }

                    String name = node.getDisplayName();
                    if (node.isRepeatable()) {
                        name += " (" + lvl + ")";
                    }

                    effects.add(name + ": " + valStr + " " + type);
                }
            }
        }

        return effects;
    }
}
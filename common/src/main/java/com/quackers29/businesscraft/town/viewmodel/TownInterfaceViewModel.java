package com.quackers29.businesscraft.town.viewmodel;
import com.quackers29.businesscraft.town.viewmodel.IViewModel;

import net.minecraft.network.FriendlyByteBuf;
import java.util.HashMap;
import java.util.Map;

/**
 * Server-authoritative view-model for the main Town Interface.
 * 
 * This class contains only display strings and status flags, ensuring the
 * client
 * acts as a "dumb terminal" with zero business logic.
 * 
 * Replaces:
 * - ContainerData integer slots in TownInterfaceMenu
 * - Client-side fallback calculations in TownInterfaceMenu
 */
public class TownInterfaceViewModel implements IViewModel {

    public enum Status {
        NORMAL, WARNING, CRITICAL, INFO
    }

    /** The numbers behind the display strings, so the client never parses text. */
    public record Figures(long population, long populationCap, long tourists, long maxTourists,
            float happiness, long workUnits, long workUnitCap) {
        private Figures(FriendlyByteBuf buf) {
            this(buf.readLong(), buf.readLong(), buf.readLong(), buf.readLong(), buf.readFloat(),
                    buf.readLong(), buf.readLong());
        }

        private void toBytes(FriendlyByteBuf buf) {
            buf.writeLong(population);
            buf.writeLong(populationCap);
            buf.writeLong(tourists);
            buf.writeLong(maxTourists);
            buf.writeFloat(happiness);
            buf.writeLong(workUnits);
            buf.writeLong(workUnitCap);
        }
    }

    private final Figures figures;

    // Basic Info
    private final String townName;
    private final String biomeFormatted;
    private final String biomeVariantFormatted;

    // Stats as Display Strings
    private final String populationDisplay; // e.g. "5/10"
    private final String touristsDisplay; // e.g. "2/5"
    private final String happinessDisplay; // e.g. "85%"
    private final String workUnitsDisplay; // e.g. "10/20"

    // Status Indicators
    private final Status populationStatus;
    private final Status happinessStatus;
    private final Status workUnitsStatus;

    // Settings (True/False state only)
    private final boolean spawningEnabled;
    private final boolean taxesEnabled;

    // Cumulative Tourism Stats (for config requirements like "tourism" and "tourism_dist")
    private final int totalTouristsArrived;
    private final double totalTouristDistance;
    private final float borderRadius;
    private final String notorietyDisplay; // tier and travelled distance

    // Warnings (Server-side validation)
    private final String primaryWarning; // e.g. "Town Hall Missing!" or empty

    // Tourism panel helpers (display-only)
    private final String waitingTouristsSummary;
    private final String recentArrivalsSummary;

    public TownInterfaceViewModel(
            String townName,
            String biomeFormatted,
            String biomeVariantFormatted,
            String populationDisplay,
            String touristsDisplay,
            String happinessDisplay,
            String workUnitsDisplay,
            Figures figures,
            Status populationStatus,
            Status happinessStatus,
            Status workUnitsStatus,
            boolean spawningEnabled,
            boolean taxesEnabled,
            int totalTouristsArrived,
            double totalTouristDistance,
            float borderRadius,
            String notorietyDisplay,
            String primaryWarning,
            String waitingTouristsSummary,
            String recentArrivalsSummary) {
        this.townName = townName;
        this.biomeFormatted = biomeFormatted;
        this.biomeVariantFormatted = biomeVariantFormatted;
        this.populationDisplay = populationDisplay;
        this.touristsDisplay = touristsDisplay;
        this.happinessDisplay = happinessDisplay;
        this.workUnitsDisplay = workUnitsDisplay;
        this.figures = figures;
        this.populationStatus = populationStatus;
        this.happinessStatus = happinessStatus;
        this.workUnitsStatus = workUnitsStatus;
        this.spawningEnabled = spawningEnabled;
        this.taxesEnabled = taxesEnabled;
        this.totalTouristsArrived = totalTouristsArrived;
        this.totalTouristDistance = totalTouristDistance;
        this.borderRadius = borderRadius;
        this.notorietyDisplay = notorietyDisplay;
        this.primaryWarning = primaryWarning;
        this.waitingTouristsSummary = waitingTouristsSummary;
        this.recentArrivalsSummary = recentArrivalsSummary;
    }

    public TownInterfaceViewModel(FriendlyByteBuf buf) {
        this.townName = buf.readUtf();
        this.biomeFormatted = buf.readUtf();
        this.biomeVariantFormatted = buf.readUtf();
        this.populationDisplay = buf.readUtf();
        this.touristsDisplay = buf.readUtf();
        this.happinessDisplay = buf.readUtf();
        this.workUnitsDisplay = buf.readUtf();
        this.figures = new Figures(buf);
        this.populationStatus = buf.readEnum(Status.class);
        this.happinessStatus = buf.readEnum(Status.class);
        this.workUnitsStatus = buf.readEnum(Status.class);
        this.spawningEnabled = buf.readBoolean();
        this.taxesEnabled = buf.readBoolean();
        this.totalTouristsArrived = buf.readInt();
        this.totalTouristDistance = buf.readDouble();
        this.borderRadius = buf.readFloat();
        this.notorietyDisplay = buf.readUtf();
        this.primaryWarning = buf.readUtf();
        this.waitingTouristsSummary = buf.readUtf();
        this.recentArrivalsSummary = buf.readUtf();
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeUtf(townName);
        buf.writeUtf(biomeFormatted);
        buf.writeUtf(biomeVariantFormatted);
        buf.writeUtf(populationDisplay);
        buf.writeUtf(touristsDisplay);
        buf.writeUtf(happinessDisplay);
        buf.writeUtf(workUnitsDisplay);
        figures.toBytes(buf);
        buf.writeEnum(populationStatus);
        buf.writeEnum(happinessStatus);
        buf.writeEnum(workUnitsStatus);
        buf.writeBoolean(spawningEnabled);
        buf.writeBoolean(taxesEnabled);
        buf.writeInt(totalTouristsArrived);
        buf.writeDouble(totalTouristDistance);
        buf.writeFloat(borderRadius);
        buf.writeUtf(notorietyDisplay);
        buf.writeUtf(primaryWarning);
        buf.writeUtf(waitingTouristsSummary);
        buf.writeUtf(recentArrivalsSummary);
    }

    // Getters
    public String getTownName() {
        return townName;
    }

    public String getBiomeFormatted() {
        return biomeFormatted;
    }

    public String getBiomeVariantFormatted() {
        return biomeVariantFormatted;
    }

    public String getPopulationDisplay() {
        return populationDisplay;
    }

    public String getTouristsDisplay() {
        return touristsDisplay;
    }

    public String getHappinessDisplay() {
        return happinessDisplay;
    }

    public String getWorkUnitsDisplay() {
        return workUnitsDisplay;
    }

    public Figures getFigures() {
        return figures;
    }

    public Status getPopulationStatus() {
        return populationStatus;
    }

    public Status getHappinessStatus() {
        return happinessStatus;
    }

    public Status getWorkUnitsStatus() {
        return workUnitsStatus;
    }

    public boolean isSpawningEnabled() {
        return spawningEnabled;
    }

    public boolean isTaxesEnabled() {
        return taxesEnabled;
    }

    public String getPrimaryWarning() {
        return primaryWarning;
    }

    public boolean hasWarning() {
        return !primaryWarning.isEmpty();
    }

    public int getTotalTouristsArrived() {
        return totalTouristsArrived;
    }

    public double getTotalTouristDistance() {
        return totalTouristDistance;
    }

    public float getBorderRadius() {
        return borderRadius;
    }

    public String getNotorietyDisplay() {
        return notorietyDisplay;
    }

    public String getWaitingTouristsSummary() {
        return waitingTouristsSummary;
    }

    public String getRecentArrivalsSummary() {
        return recentArrivalsSummary;
    }
}

package com.quackers29.businesscraft.network.packets.ui;

import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.network.BCPacket;
import com.quackers29.businesscraft.network.PacketContext;
import com.quackers29.businesscraft.network.ServerPacketGuards;

import net.minecraft.network.FriendlyByteBuf;

import java.util.HashMap;
import java.util.Map;

public class TownOverviewSyncPacket implements BCPacket {
    private final float happiness;
    private final String biome;
    private final String biomeVariant;
    private final String currentResearch;
    private final float researchProgress; // days
    private final int dailyTickInterval;
    private final Map<String, Float> activeProductions;
    private final Map<String, Integer> upgradeLevels;
    private final float populationCap;
    private final long totalTouristsArrived;
    private final double totalTouristDistance;
    private final float borderRadius;
    private final Map<String, Float> aiScores;

    public TownOverviewSyncPacket(float happiness, String biome, String biomeVariant, String currentResearch,
            float researchProgress,
            int dailyTickInterval, Map<String, Float> activeProductions, Map<String, Integer> upgradeLevels,
            float populationCap, long totalTouristsArrived, double totalTouristDistance, float borderRadius,
            Map<String, Float> aiScores) {
        this.happiness = happiness;
        this.biome = biome;
        this.biomeVariant = biomeVariant;
        this.currentResearch = currentResearch != null ? currentResearch : "";
        this.researchProgress = researchProgress;
        this.dailyTickInterval = dailyTickInterval;
        this.activeProductions = activeProductions != null ? activeProductions : new HashMap<>();
        this.upgradeLevels = upgradeLevels != null ? new HashMap<>(upgradeLevels) : new HashMap<>();
        this.populationCap = populationCap;
        this.totalTouristsArrived = totalTouristsArrived;
        this.totalTouristDistance = totalTouristDistance;
        this.borderRadius = borderRadius;
        this.aiScores = aiScores != null ? aiScores : new HashMap<>();
    }

    public TownOverviewSyncPacket(FriendlyByteBuf buf) {
        this.happiness = buf.readFloat();
        this.biome = buf.readUtf();
        this.biomeVariant = buf.readUtf();
        this.currentResearch = buf.readUtf();
        this.researchProgress = buf.readFloat();
        this.dailyTickInterval = buf.readInt();
        this.populationCap = buf.readFloat();
        this.totalTouristsArrived = buf.readLong();
        this.totalTouristDistance = buf.readDouble();
        this.borderRadius = buf.readFloat();

        int size = ServerPacketGuards.readBoundedSize(buf);
        this.activeProductions = new HashMap<>(size);
        for (int i = 0; i < size; i++) {
            String key = buf.readUtf();
            float val = buf.readFloat();
            this.activeProductions.put(key, val);
        }

        int upgradesSize = ServerPacketGuards.readBoundedSize(buf);
        this.upgradeLevels = new HashMap<>(upgradesSize);
        for (int i = 0; i < upgradesSize; i++) {
            String key = buf.readUtf();
            int lvl = buf.readInt();
            this.upgradeLevels.put(key, lvl);
        }

        int scoresSize = ServerPacketGuards.readBoundedSize(buf);
        this.aiScores = new HashMap<>(scoresSize);
        for (int i = 0; i < scoresSize; i++) {
            String key = buf.readUtf();
            float val = buf.readFloat();
            this.aiScores.put(key, val);
        }
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeFloat(happiness);
        buf.writeUtf(biome != null ? biome : "Unknown");
        buf.writeUtf(biomeVariant != null ? biomeVariant : "Unknown");
        buf.writeUtf(currentResearch != null ? currentResearch : "");
        buf.writeFloat(researchProgress);
        buf.writeInt(dailyTickInterval);
        buf.writeFloat(populationCap);
        buf.writeLong(totalTouristsArrived);
        buf.writeDouble(totalTouristDistance);
        buf.writeFloat(borderRadius);

        buf.writeInt(activeProductions.size());
        for (Map.Entry<String, Float> entry : activeProductions.entrySet()) {
            buf.writeUtf(entry.getKey());
            buf.writeFloat(entry.getValue());
        }

        buf.writeInt(upgradeLevels.size());
        for (Map.Entry<String, Integer> entry : upgradeLevels.entrySet()) {
            buf.writeUtf(entry.getKey());
            buf.writeInt(entry.getValue());
        }

        buf.writeInt(aiScores.size());
        for (Map.Entry<String, Float> entry : aiScores.entrySet()) {
            buf.writeUtf(entry.getKey());
            buf.writeFloat(entry.getValue());
        }
    }

    public static TownOverviewSyncPacket decode(FriendlyByteBuf buf) {
        return new TownOverviewSyncPacket(buf);
    }

    public void handle(PacketContext context) {
        context.enqueueWork(() -> {
            com.quackers29.businesscraft.api.ClientHelper clientHelper = PlatformAccess.getClient();
            if (clientHelper != null) {
                clientHelper.updateTownOverviewData(happiness, biome, biomeVariant, currentResearch, researchProgress,
                        dailyTickInterval,
                        activeProductions, upgradeLevels, populationCap, (int) totalTouristsArrived,
                        totalTouristDistance, borderRadius, aiScores);
            }
        });
    }

    public float getHappiness() { return happiness; }
    public String getBiome() { return biome; }
    public String getBiomeVariant() { return biomeVariant; }
    public String getCurrentResearch() { return currentResearch; }
    public float getResearchProgress() { return researchProgress; }
    public int getDailyTickInterval() { return dailyTickInterval; }
    public Map<String, Float> getActiveProductions() { return activeProductions; }
    public Map<String, Integer> getUpgradeLevels() { return upgradeLevels; }
    public float getPopulationCap() { return populationCap; }
    public long getTotalTouristsArrived() { return totalTouristsArrived; }
    public double getTotalTouristDistance() { return totalTouristDistance; }
    public float getBorderRadius() { return borderRadius; }
    public Map<String, Float> getAiScores() { return aiScores; }
}

package com.quackers29.businesscraft.entity;

import net.minecraft.nbt.CompoundTag;

import java.util.function.Consumer;

/** Restores a tourist's travelled distance, including the value clients see. */
final class TouristDistanceNbt {
    static final String KEY = "TotalDistanceTraveled";

    private TouristDistanceNbt() {
    }

    static double load(CompoundTag tag, double current, Consumer<Float> sync) {
        double distance = tag.contains(KEY) ? tag.getDouble(KEY) : current;
        sync.accept((float) distance);
        return distance;
    }
}

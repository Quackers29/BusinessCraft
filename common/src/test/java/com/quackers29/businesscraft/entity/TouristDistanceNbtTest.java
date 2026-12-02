package com.quackers29.businesscraft.entity;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/** V1 follow-up Phase 3: a reloaded tourist showed zero distance to clients. */
class TouristDistanceNbtTest {

    @Test
    void loadedDistanceIsSyncedToClients() {
        CompoundTag tag = new CompoundTag();
        tag.putDouble(TouristDistanceNbt.KEY, 123.5);
        AtomicReference<Float> synced = new AtomicReference<>();

        assertEquals(123.5, TouristDistanceNbt.load(tag, 0, synced::set));
        assertEquals(123.5f, synced.get());
    }
}

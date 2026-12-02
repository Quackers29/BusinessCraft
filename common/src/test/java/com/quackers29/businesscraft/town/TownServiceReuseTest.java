package com.quackers29.businesscraft.town;

import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.town.service.TownService;
import com.quackers29.businesscraft.town.service.TownValidationService;
import com.quackers29.businesscraft.util.BCError;
import com.quackers29.businesscraft.util.Result;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class TownServiceReuseTest {

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    private static final class CountingTownService extends TownService {
        int spawnChecks;
        int maxChecks;
        int adds;
        int removes;

        CountingTownService() {
            super(new TownValidationService());
        }

        @Override
        public Result<Boolean, BCError.TownError> canSpawnTourists(Town town) {
            spawnChecks++;
            return Result.success(false);
        }

        @Override
        public Result<Integer, BCError.TownError> calculateMaxTourists(Town town) {
            maxChecks++;
            return Result.success(4);
        }

        @Override
        public Result<Void, BCError.TownError> addTourist(Town town) {
            adds++;
            return Result.success(null);
        }

        @Override
        public Result<Void, BCError.TownError> removeTourist(Town town) {
            removes++;
            return Result.success(null);
        }
    }

    @Test
    @SuppressWarnings("deprecation")
    void hotPathsUseTheOneInjectedService() {
        CountingTownService service = new CountingTownService();
        Town town = new Town(UUID.randomUUID(), BlockPos.ZERO, "Reuse", service);

        for (int i = 0; i < 3; i++) {
            town.canSpawnTourists();
            town.calculateMaxTouristsFromPopulation();
            town.addTourist();
            town.removeTourist();
        }

        assertEquals(3, service.spawnChecks);
        assertEquals(3, service.maxChecks);
        assertEquals(3, service.adds);
        assertEquals(3, service.removes);
    }

    @Test
    @SuppressWarnings("deprecation")
    void defaultTownKeepsTheSameServiceAcrossCalls() throws ReflectiveOperationException {
        Town town = new Town(UUID.randomUUID(), BlockPos.ZERO, "Cached");
        Field field = Town.class.getDeclaredField("townService");
        field.setAccessible(true);
        Object before = field.get(town);

        town.canSpawnTourists();
        town.calculateMaxTouristsFromPopulation();

        assertNotNull(before);
        assertSame(before, field.get(town));
    }
}

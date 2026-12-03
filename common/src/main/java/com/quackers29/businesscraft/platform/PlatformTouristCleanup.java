package com.quackers29.businesscraft.platform;

import com.quackers29.businesscraft.entity.TouristEntity;
import com.quackers29.businesscraft.town.utils.TownNotificationUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * When a platform is removed, loaded tourists that were spawned on it are dismissed and the origin
 * town's tourist count is reduced. Tourists in unloaded chunks are left alone; their existing expiry
 * path still updates the count when that chunk loads.
 */
public final class PlatformTouristCleanup {
    private PlatformTouristCleanup() {
    }

    public static int dismissLoaded(ServerLevel level, UUID platformId) {
        if (level == null || platformId == null) {
            return 0;
        }
        return forEachSnapshot(level.getAllEntities(),
                entity -> entity instanceof TouristEntity tourist
                        && platformId.equals(tourist.getSpawnPlatformId()),
                entity -> {
                    UUID origin = ((TouristEntity) entity).getOriginTownId();
                    if (origin != null) {
                        TownNotificationUtils.removeTouristFromOrigin(level, origin);
                    }
                    entity.discard();
                });
    }

    /**
     * Collects the matches before acting on any, so {@code action} may remove entries from
     * {@code live} (discarding an entity does) without breaking the iteration.
     *
     * @return the number of matches
     */
    static <T> int forEachSnapshot(Iterable<T> live, Predicate<? super T> match, Consumer<? super T> action) {
        List<T> matches = new ArrayList<>();
        for (T item : live) {
            if (match.test(item)) {
                matches.add(item);
            }
        }
        matches.forEach(action);
        return matches.size();
    }
}

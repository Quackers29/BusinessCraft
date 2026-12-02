package com.quackers29.businesscraft.platform;

import net.minecraft.core.BlockPos;

import java.util.Optional;
import java.util.function.Predicate;

/**
 * The ticket machine's sign lamp. It shines only while the interface is linked and that platform
 * is enabled. A disabled platform, or an interface whose Town Centre is gone, stays dark.
 */
public final class PlatformLamp {
    public static final int LIT_LEVEL = 10;

    private PlatformLamp() {
    }

    public static boolean isLit(boolean interfaceActive, boolean platformEnabled) {
        return interfaceActive && platformEnabled;
    }

    /**
     * The lamp state for an interface, or empty when it cannot be known because the Town Centre chunk
     * is not loaded; the lamp is then left as it is. {@code platformEnabled} is only asked for a
     * loaded Town Centre.
     */
    public static Optional<Boolean> resolve(boolean interfaceActive, BlockPos townCentre,
            Predicate<BlockPos> isLoaded, Predicate<BlockPos> platformEnabled) {
        if (!interfaceActive || townCentre == null) {
            return Optional.of(false);
        }
        if (!isLoaded.test(townCentre)) {
            return Optional.empty();
        }
        return Optional.of(isLit(true, platformEnabled.test(townCentre)));
    }

    public static int emission(boolean lit) {
        return lit ? LIT_LEVEL : 0;
    }
}

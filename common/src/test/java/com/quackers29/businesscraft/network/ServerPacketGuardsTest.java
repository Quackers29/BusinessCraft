package com.quackers29.businesscraft.network;

import com.quackers29.businesscraft.config.ConfigLoader;
import com.quackers29.businesscraft.network.packets.platform.SetPlatformDestinationModePacket;
import com.quackers29.businesscraft.network.packets.town.SetTownNamePacket;
import com.quackers29.businesscraft.network.packets.ui.LeaderboardDataRequestPacket;
import com.quackers29.businesscraft.network.packets.ui.RequestContractListPacket;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link ServerPacketGuards}: configurable reach, permission checks,
 * numeric clamping, slot/item/bid validation, string limits, and C2S decode rejection.
 */
class ServerPacketGuardsTest {

    private double savedMaxReach;
    private int savedAdminPerm;
    private int savedMaxTownNameLen;
    private int savedMaxPlatformNameLen;
    private int savedMaxPacketStringLen;
    private int savedMaxPageSize;
    private int savedMaxPageIndex;
    private int savedMaxStorageSlot;
    private int savedMaxItemTransfer;
    private float savedMaxBidAmount;
    private int savedMaxCollectionSize;

    @BeforeEach
    void snapshotConfig() {
        savedMaxReach = ConfigLoader.maxInteractionReach;
        savedAdminPerm = ConfigLoader.adminPermissionLevel;
        savedMaxTownNameLen = ConfigLoader.maxTownNameLength;
        savedMaxPlatformNameLen = ConfigLoader.maxPlatformNameLength;
        savedMaxPacketStringLen = ConfigLoader.maxPacketStringLength;
        savedMaxPageSize = ConfigLoader.maxContractPageSize;
        savedMaxPageIndex = ConfigLoader.maxContractPageIndex;
        savedMaxStorageSlot = ConfigLoader.maxStorageSlotIndex;
        savedMaxItemTransfer = ConfigLoader.maxItemTransferCount;
        savedMaxBidAmount = ConfigLoader.maxBidAmount;
        savedMaxCollectionSize = ConfigLoader.maxPacketCollectionSize;
    }

    @AfterEach
    void restoreConfig() {
        ConfigLoader.maxInteractionReach = savedMaxReach;
        ConfigLoader.adminPermissionLevel = savedAdminPerm;
        ConfigLoader.maxTownNameLength = savedMaxTownNameLen;
        ConfigLoader.maxPlatformNameLength = savedMaxPlatformNameLen;
        ConfigLoader.maxPacketStringLength = savedMaxPacketStringLen;
        ConfigLoader.maxContractPageSize = savedMaxPageSize;
        ConfigLoader.maxContractPageIndex = savedMaxPageIndex;
        ConfigLoader.maxStorageSlotIndex = savedMaxStorageSlot;
        ConfigLoader.maxItemTransferCount = savedMaxItemTransfer;
        ConfigLoader.maxBidAmount = savedMaxBidAmount;
        ConfigLoader.maxPacketCollectionSize = savedMaxCollectionSize;
    }

    @Test
    void reachGuardRespectsConfiguredMaxInteractionReach() {
        BlockPos block = new BlockPos(0, 64, 0);

        // Default 8.0 blocks
        assertEquals(8.0, ServerPacketGuards.maxReachBlocks(), 1e-9);
        assertTrue(ServerPacketGuards.withinReach(8.5, 64.5, 0.5, block));
        assertFalse(ServerPacketGuards.withinReach(8.6, 64.5, 0.5, block));

        // Lowered to 4.0 blocks
        ConfigLoader.maxInteractionReach = 4.0;
        assertEquals(16.0, ServerPacketGuards.maxReachDistanceSqr(), 1e-9);
        assertTrue(ServerPacketGuards.withinReach(4.5, 64.5, 0.5, block));
        assertFalse(ServerPacketGuards.withinReach(4.6, 64.5, 0.5, block));

        // Raised to 12.0 blocks
        ConfigLoader.maxInteractionReach = 12.0;
        assertTrue(ServerPacketGuards.withinReach(12.5, 64.5, 0.5, block));
        assertFalse(ServerPacketGuards.withinReach(12.6, 64.5, 0.5, block));
    }

    @Test
    void townBoundaryGuardEnforcesRadius() {
        BlockPos centre = new BlockPos(10, 64, 10);
        assertTrue(ServerPacketGuards.withinTownBoundary(new BlockPos(20, 64, 10), centre, 10));
        assertFalse(ServerPacketGuards.withinTownBoundary(new BlockPos(21, 64, 10), centre, 10));
        assertFalse(ServerPacketGuards.withinTownBoundary(null, centre, 10));
        assertFalse(ServerPacketGuards.withinTownBoundary(centre, centre, -1));
    }

    @Test
    void adminPermissionGuardRespectsConfiguredLevel() {
        // Default level 2
        assertEquals(2, ServerPacketGuards.adminPermissionLevel());
        assertFalse(ServerPacketGuards.hasAdminPermission(0));
        assertFalse(ServerPacketGuards.hasAdminPermission(1));
        assertTrue(ServerPacketGuards.hasAdminPermission(2));
        assertTrue(ServerPacketGuards.hasAdminPermission(4));

        // Raised to 3
        ConfigLoader.adminPermissionLevel = 3;
        assertFalse(ServerPacketGuards.hasAdminPermission(2));
        assertTrue(ServerPacketGuards.hasAdminPermission(3));

        // Out-of-range values clamp safely to 0..4
        ConfigLoader.adminPermissionLevel = 99;
        assertEquals(4, ServerPacketGuards.adminPermissionLevel());
        ConfigLoader.adminPermissionLevel = -5;
        assertEquals(0, ServerPacketGuards.adminPermissionLevel());
    }

    @Test
    void pagingAndIntClampingRespectConfigBounds() {
        ConfigLoader.maxContractPageIndex = 50;
        ConfigLoader.maxContractPageSize = 40;

        assertEquals(0, ServerPacketGuards.clampPageIndex(-10));
        assertEquals(0, ServerPacketGuards.clampPageIndex(Integer.MIN_VALUE));
        assertEquals(12, ServerPacketGuards.clampPageIndex(12));
        assertEquals(50, ServerPacketGuards.clampPageIndex(500));
        assertEquals(50, ServerPacketGuards.clampPageIndex(Integer.MAX_VALUE));

        assertEquals(1, ServerPacketGuards.clampContractPageSize(0));
        assertEquals(1, ServerPacketGuards.clampContractPageSize(-5));
        assertEquals(20, ServerPacketGuards.clampContractPageSize(20));
        assertEquals(40, ServerPacketGuards.clampContractPageSize(Integer.MAX_VALUE));
    }

    @Test
    void storageSlotAndItemCountValidation() {
        ConfigLoader.maxStorageSlotIndex = 17;
        ConfigLoader.maxItemTransferCount = 64;

        assertTrue(ServerPacketGuards.isValidStorageSlot(-1, true));
        assertFalse(ServerPacketGuards.isValidStorageSlot(-1, false));
        assertFalse(ServerPacketGuards.isValidStorageSlot(-2, true));
        assertTrue(ServerPacketGuards.isValidStorageSlot(0, false));
        assertTrue(ServerPacketGuards.isValidStorageSlot(17, false));
        assertFalse(ServerPacketGuards.isValidStorageSlot(18, false));

        assertFalse(ServerPacketGuards.isValidItemCount(0));
        assertFalse(ServerPacketGuards.isValidItemCount(-1));
        assertTrue(ServerPacketGuards.isValidItemCount(1));
        assertTrue(ServerPacketGuards.isValidItemCount(64));
        assertFalse(ServerPacketGuards.isValidItemCount(65));
    }

    @Test
    void bidAmountValidationRejectsNonFiniteNegativeAndOversized() {
        ConfigLoader.maxBidAmount = 5000.0f;

        assertTrue(ServerPacketGuards.isValidBidAmount(0.0f));
        assertTrue(ServerPacketGuards.isValidBidAmount(250.5f));
        assertTrue(ServerPacketGuards.isValidBidAmount(5000.0f));
        assertFalse(ServerPacketGuards.isValidBidAmount(-0.01f));
        assertFalse(ServerPacketGuards.isValidBidAmount(5000.01f));
        assertFalse(ServerPacketGuards.isValidBidAmount(Float.NaN));
        assertFalse(ServerPacketGuards.isValidBidAmount(Float.POSITIVE_INFINITY));
        assertFalse(ServerPacketGuards.isValidBidAmount(Float.NEGATIVE_INFINITY));
    }

    @Test
    void stringSanitizationAndBoundedC2SDecode() {
        ConfigLoader.maxTownNameLength = 12;
        ConfigLoader.maxPacketStringLength = 16;

        assertEquals("Oakville", ServerPacketGuards.sanitizeName("  Oakville  ", 12));
        assertNull(ServerPacketGuards.sanitizeName("   ", 12));
        assertNull(ServerPacketGuards.sanitizeName("1234567890123", 12));
        assertNull(ServerPacketGuards.sanitizeName("Bad\nName", 12));
        assertNull(ServerPacketGuards.sanitizeName("Bad\0Name", 12));

        // Over-length town name in raw buffer must be rejected at decode time
        FriendlyByteBuf longNameBuf = new FriendlyByteBuf(Unpooled.buffer());
        longNameBuf.writeBlockPos(BlockPos.ZERO);
        longNameBuf.writeUtf("ThisTownNameIsWayTooLong");
        assertThrows(DecoderException.class, () -> SetTownNamePacket.decode(longNameBuf));
        longNameBuf.release();

        // Over-length leaderboard town name rejected at decode time
        FriendlyByteBuf longLeaderboardBuf = new FriendlyByteBuf(Unpooled.buffer());
        longLeaderboardBuf.writeUtf("ThisTownNameIsWayTooLong");
        assertThrows(DecoderException.class, () -> LeaderboardDataRequestPacket.decode(longLeaderboardBuf));
        longLeaderboardBuf.release();

        // Over-length contract tab string rejected at decode time
        FriendlyByteBuf longTabBuf = new FriendlyByteBuf(Unpooled.buffer());
        longTabBuf.writeUtf("this_tab_name_is_far_too_long");
        longTabBuf.writeInt(0);
        longTabBuf.writeInt(20);
        longTabBuf.writeBoolean(false);
        assertThrows(DecoderException.class, () -> RequestContractListPacket.decode(longTabBuf));
        longTabBuf.release();

        // Unknown destination mode string decodes to null (rejected by handler)
        FriendlyByteBuf badModeBuf = new FriendlyByteBuf(Unpooled.buffer());
        badModeBuf.writeBlockPos(BlockPos.ZERO);
        badModeBuf.writeUUID(UUID.randomUUID());
        badModeBuf.writeUtf("not_a_mode");
        SetPlatformDestinationModePacket decoded = SetPlatformDestinationModePacket.decode(badModeBuf);
        assertNull(decoded.getMode());
        badModeBuf.release();
    }

    @Test
    void readBoundedSizeEnforcesConfiguredCollectionCap() {
        ConfigLoader.maxPacketCollectionSize = 10;

        FriendlyByteBuf okBuf = new FriendlyByteBuf(Unpooled.buffer());
        okBuf.writeInt(10);
        assertEquals(10, ServerPacketGuards.readBoundedSize(okBuf));
        okBuf.release();

        FriendlyByteBuf tooLargeBuf = new FriendlyByteBuf(Unpooled.buffer());
        tooLargeBuf.writeInt(11);
        assertThrows(IllegalArgumentException.class, () -> ServerPacketGuards.readBoundedSize(tooLargeBuf));
        tooLargeBuf.release();

        FriendlyByteBuf negativeBuf = new FriendlyByteBuf(Unpooled.buffer());
        negativeBuf.writeInt(-1);
        assertThrows(IllegalArgumentException.class, () -> ServerPacketGuards.readBoundedSize(negativeBuf));
        negativeBuf.release();
    }
}

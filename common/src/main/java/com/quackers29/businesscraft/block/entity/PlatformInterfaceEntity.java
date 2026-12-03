package com.quackers29.businesscraft.block.entity;

import com.quackers29.businesscraft.config.PlatformConfig;
import com.quackers29.businesscraft.mc.McCoords;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.block.PlatformInterfaceBlock;
import com.quackers29.businesscraft.config.ConfigLoader;
import com.quackers29.businesscraft.platform.Platform;
import com.quackers29.businesscraft.platform.PlatformLamp;
import com.quackers29.businesscraft.platform.PlatformPlacement;
import com.quackers29.businesscraft.platform.PlatformTouristCleanup;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownLifecycleHooks;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.town.data.PlatformManager;
import com.quackers29.businesscraft.util.LoadedBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * A placed platform. It never owns a town. While linked, the town's platform list holds the path,
 * enabled flag, and destination allow-list. This block only remembers which town and which platform.
 */
public class PlatformInterfaceEntity extends BlockEntity {
    private static final double INACTIVE_NOTICE_RADIUS = 32.0;

    public static final String REASON_TOWN_GONE = "businesscraft.platform_interface.town_gone";
    public static final String REASON_AT_CAP = "businesscraft.platform_interface.at_cap";
    public static final String REASON_DUPLICATE = "businesscraft.platform_interface.duplicate_owner";
    public static final String REASON_NOT_OWNER = "businesscraft.platform_interface.not_owner";
    public static final String REASON_NOT_LINKED = "businesscraft.platform_interface.not_linked";

    private UUID townId;
    private UUID platformId;
    private BlockPos townCentre;
    private boolean active;
    private String inactiveReason = REASON_NOT_LINKED;
    /** Chunk load has no shared hook on both loaders, so the first server tick refreshes the link. */
    private boolean refreshedAfterLoad;
    /** The town data the link was last checked against; it is re-checked only when this changes. */
    private PlatformManager checkedPlatforms;
    private int checkedRevision;
    private int checkedCap;
    /** {@link TownManager#getTownAdditions()} at the last attempt to link an unlinked block. */
    private int linkAttemptedAt = -1;

    public PlatformInterfaceEntity(BlockPos pos, BlockState state) {
        super(platformInterfaceType(), pos, state);
    }

    @SuppressWarnings("unchecked")
    private static net.minecraft.world.level.block.entity.BlockEntityType<PlatformInterfaceEntity> platformInterfaceType() {
        return (net.minecraft.world.level.block.entity.BlockEntityType<PlatformInterfaceEntity>) PlatformAccess
                .getBlockEntities().getPlatformInterfaceEntityType();
    }

    public void link(UUID townId, UUID platformId, BlockPos townCentre) {
        this.townId = townId;
        this.platformId = platformId;
        this.townCentre = townCentre == null ? null : townCentre.immutable();
        this.active = true;
        this.inactiveReason = null;
        syncToClients();
        syncLamp();
    }

    public UUID getTownId() {
        return townId;
    }

    public UUID getPlatformId() {
        return platformId;
    }

    public BlockPos getTownCentre() {
        return townCentre;
    }

    public boolean isActive() {
        return active;
    }

    public String getInactiveReason() {
        return inactiveReason;
    }

    public void markInactive(String reasonKey) {
        String reason = reasonKey == null ? REASON_NOT_LINKED : reasonKey;
        boolean changed = active || !reason.equals(inactiveReason);
        active = false;
        inactiveReason = reason;
        if (changed) {
            syncToClients();
            announce(reason);
        }
        syncLamp();
    }

    public void markActive() {
        if (!active || inactiveReason != null) {
            active = true;
            inactiveReason = null;
            syncToClients();
        }
        syncLamp();
    }

    /**
     * Matches the sign lamp to the link and the platform's enabled flag, and sends the block state
     * to clients. Inactive interfaces, including those whose town was removed, stay dark.
     */
    public void syncLamp() {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        Platform platform = active && townId != null ? ownPlatform(TownManager.get(server).getTown(townId)) : null;
        boolean lit = PlatformLamp.isLit(active, platform != null && platform.isEnabled());
        BlockState state = getBlockState();
        if (state.hasProperty(PlatformInterfaceBlock.LIT) && state.getValue(PlatformInterfaceBlock.LIT) != lit) {
            server.setBlock(worldPosition, state.setValue(PlatformInterfaceBlock.LIT, lit), Block.UPDATE_ALL);
        }
    }

    private Platform ownPlatform(Town town) {
        return town == null || platformId == null ? null : town.getPlatformManager().getPlatform(platformId);
    }

    /** Sends clients the new platform list now if the Town Centre is loaded; otherwise it goes with the chunk. */
    private static void syncTownCentre(ServerLevel level, Town town) {
        TownInterfaceEntity centre = LoadedBlockEntities.get(level, town.getPosition(), TownInterfaceEntity.class);
        if (centre != null) {
            centre.syncPlatforms();
        }
    }

    private void syncToClients() {
        setChanged();
        if (level != null && !level.isClientSide()) {
            net.minecraft.world.level.block.state.BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, 3);
        }
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    private void announce(String reasonKey) {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        Component message = Component.translatable("businesscraft.platform_interface.inactive",
                com.quackers29.businesscraft.platform.PlatformPlacement.message(reasonKey));
        Vec3 centre = Vec3.atCenterOf(getBlockPos());
        for (ServerPlayer player : server.players()) {
            double notice = INACTIVE_NOTICE_RADIUS;
            if (player.distanceToSqr(centre) <= notice * notice) {
                player.displayClientMessage(message, false);
            }
        }
    }

    public void refreshLink(ServerLevel level) {
        if (townId == null || platformId == null) {
            if (active) {
                markInactive(REASON_NOT_LINKED);
            } else {
                if (inactiveReason == null) {
                    inactiveReason = REASON_NOT_LINKED;
                }
                syncLamp();
            }
            return;
        }
        Town town = TownManager.get(level).getTown(townId);
        if (town == null) {
            markInactive(REASON_TOWN_GONE);
            return;
        }
        if (townCentre == null) {
            townCentre = town.getPosition().immutable();
        }
        PlatformManager.RelinkResult result = town.getPlatformManager().relink(platformId, getBlockPos());
        switch (result) {
            case LINKED -> markActive();
            case RELINKED -> {
                markActive();
                syncTownCentre(level, town);
            }
            case AT_CAP -> markInactive(REASON_AT_CAP);
            case DUPLICATE -> markInactive(REASON_DUPLICATE);
            case NOT_OURS -> markInactive(REASON_NOT_OWNER);
        }
    }

    /**
     * Called when this block is broken. Removes the platform it owns and dismisses loaded tourists on it.
     * A duplicate block that does not own the platform leaves the real one in place.
     */
    public void onBroken(ServerLevel level) {
        if (townId == null || platformId == null) {
            return;
        }
        Town town = TownManager.get(level).getTown(townId);
        Platform platform = ownPlatform(town);
        if (platform == null || !McCoords.coord(getBlockPos()).equals(platform.getInterfacePos())) {
            return;
        }
        town.getPlatformManager().removePlatform(platformId);
        PlatformTouristCleanup.dismissLoaded(level, platformId);
        syncTownCentre(level, town);
    }

    /**
     * Keeps the link in step with the town and reports the platform as live, which is what drives its
     * tourists. Ticks only while this chunk does; the Town Centre chunk is not involved.
     */
    public void tickServer() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        TownManager manager = TownManager.get(serverLevel);
        if ((townId == null || platformId == null) && linkAttemptedAt != manager.getTownAdditions()) {
            linkAttemptedAt = manager.getTownAdditions();
            PlatformPlacement.Reject reject = TownLifecycleHooks.linkPlatform(serverLevel, this);
            if (reject != null) {
                markInactive(reject.translationKey());
            }
        }
        Town town = townId == null ? null : manager.getTown(townId);
        if (!refreshedAfterLoad || linkInputsChanged(town)) {
            refreshedAfterLoad = true;
            refreshLink(serverLevel);
            rememberLinkInputs(town);
        }
        Platform platform = active ? ownPlatform(town) : null;
        if (platform != null && McCoords.coord(getBlockPos()).equals(platform.getInterfacePos())) {
            manager.getPlatformTourists().platformTicked(townId, platformId);
        }
    }

    private boolean linkInputsChanged(Town town) {
        PlatformManager platforms = town == null ? null : town.getPlatformManager();
        return platforms != checkedPlatforms
                || (platforms != null && platforms.getRevision() != checkedRevision)
                || checkedCap != PlatformConfig.get().maxPerTown;
    }

    private void rememberLinkInputs(Town town) {
        checkedPlatforms = town == null ? null : town.getPlatformManager();
        checkedRevision = checkedPlatforms == null ? 0 : checkedPlatforms.getRevision();
        checkedCap = PlatformConfig.get().maxPerTown;
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        writeLink(tag);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        readLink(tag);
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = super.getUpdateTag();
        writeLink(tag);
        return tag;
    }

    private void writeLink(CompoundTag tag) {
        writeLink(tag, townId, platformId, townCentre, active, inactiveReason);
    }

    public static void writeLink(CompoundTag tag, UUID townId, UUID platformId, BlockPos townCentre,
            boolean active, String inactiveReason) {
        if (townId != null) {
            tag.putUUID("TownId", townId);
        }
        if (platformId != null) {
            tag.putUUID("PlatformId", platformId);
        }
        if (townCentre != null) {
            tag.putInt("TownX", townCentre.getX());
            tag.putInt("TownY", townCentre.getY());
            tag.putInt("TownZ", townCentre.getZ());
        }
        tag.putBoolean("Active", active);
        if (inactiveReason != null) {
            tag.putString("InactiveReason", inactiveReason);
        }
    }

    private void readLink(CompoundTag tag) {
        LinkRecord link = readLinkRecord(tag);
        townId = link.townId;
        platformId = link.platformId;
        townCentre = link.townCentre;
        active = link.active;
        inactiveReason = link.inactiveReason;
    }

    public static LinkRecord readLinkRecord(CompoundTag tag) {
        UUID townId = tag.hasUUID("TownId") ? tag.getUUID("TownId") : null;
        UUID platformId = tag.hasUUID("PlatformId") ? tag.getUUID("PlatformId") : null;
        BlockPos townCentre = tag.contains("TownX")
                ? new BlockPos(tag.getInt("TownX"), tag.getInt("TownY"), tag.getInt("TownZ"))
                : null;
        boolean active = tag.getBoolean("Active");
        String inactiveReason = tag.contains("InactiveReason") ? tag.getString("InactiveReason") : null;
        if (!active && inactiveReason == null) {
            inactiveReason = REASON_NOT_LINKED;
        }
        return new LinkRecord(townId, platformId, townCentre, active, inactiveReason);
    }

    public static final class LinkRecord {
        public final UUID townId;
        public final UUID platformId;
        public final BlockPos townCentre;
        public final boolean active;
        public final String inactiveReason;

        LinkRecord(UUID townId, UUID platformId, BlockPos townCentre, boolean active, String inactiveReason) {
            this.townId = townId;
            this.platformId = platformId;
            this.townCentre = townCentre;
            this.active = active;
            this.inactiveReason = inactiveReason;
        }
    }
}

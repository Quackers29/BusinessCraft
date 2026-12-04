package com.quackers29.businesscraft.block;

import com.quackers29.businesscraft.config.GeneralConfig;
import com.quackers29.businesscraft.mc.McCoords;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.block.entity.TownInterfaceEntity;
import com.quackers29.businesscraft.platform.Platform;

import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownLifecycleHooks;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.town.data.SlotBasedStorage;
import com.quackers29.businesscraft.menu.TownInterfaceMenu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import com.quackers29.businesscraft.contract.ContractBoard;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;

import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.quackers29.businesscraft.debug.DebugConfig;
import java.util.UUID;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import com.quackers29.businesscraft.item.ItemHints;
import net.minecraft.core.particles.ParticleTypes;

public class TownInterfaceBlock extends BaseEntityBlock {
    private static final Logger LOGGER = LoggerFactory.getLogger("BusinessCraft/TownInterfaceBlock");
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 16, 15);

    public TownInterfaceBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, Direction.NORTH));
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        ItemHints.append(tooltip, "town_interface", ItemHints.TOWN_INTERFACE_LINES);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide) {
            BlockEntity entity = level.getBlockEntity(pos);
            if (entity instanceof TownInterfaceEntity townInterface) {
                if (player instanceof ServerPlayer serverPlayer) {
                    PlatformAccess.getNetwork().openScreen(serverPlayer, new MenuProvider() {
                        @Override
                        public Component getDisplayName() {
                            return Component.translatable("block.businesscraft.town_interface");
                        }

                        @Override
                        public AbstractContainerMenu createMenu(int windowId, Inventory inventory, Player player) {
                            return new TownInterfaceMenu(windowId, inventory, pos);
                        }
                    }, pos);
                }
            } else {
                LOGGER.error("Failed to get TownInterfaceEntity at position: {}", pos);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return PlatformAccess.getBlockEntities().getTownInterfaceEntityType().create(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
            BlockEntityType<T> type) {
        return createTickerHelper(type,
                (net.minecraft.world.level.block.entity.BlockEntityType<TownInterfaceEntity>) PlatformAccess
                        .getBlockEntities().getTownInterfaceEntityType(),
                (lvl, pos, blockState, blockEntity) -> ((TownInterfaceEntity) blockEntity).tick(lvl, pos, blockState,
                        (TownInterfaceEntity) blockEntity));
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer,
            ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);

        if (!level.isClientSide()) {
            DebugConfig.debug(LOGGER, DebugConfig.TOWN_MANAGER, "Setting up town interface block at position: {}", pos);
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof TownInterfaceEntity townInterface) {
                if (level instanceof ServerLevel serverLevel) {
                    TownManager townManager = TownManager.get(serverLevel);

                    if (!townManager.canPlaceTownAt(pos)) {
                        level.removeBlock(pos, false);
                        if (placer instanceof ServerPlayer player) {
                            String errorMessage = townManager.getTownPlacementError(pos);
                            if (errorMessage == null) {
                                errorMessage = "Town cannot be placed here due to boundary conflicts";
                            }

                            player.displayClientMessage(net.minecraft.network.chat.Component.literal(
                                    "Town cannot be placed here - " + errorMessage), false);
                            PlacementRefund.refund(player.isCreative(), stack);
                        }
                        return;
                    }

                    TownLifecycleHooks.foundTown(serverLevel, townInterface);

                    townInterface.setChanged();
                    serverLevel.sendBlockUpdated(pos, state, state, 3);
                }
            } else {
                LOGGER.error("Failed to get TownInterfaceEntity at position: {}", pos);
            }
        }
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock())) {
            if (level.getBlockEntity(pos) instanceof TownInterfaceEntity townInterface
                    && !level.isClientSide() && level instanceof ServerLevel serverLevel) {
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(),
                        townInterface.removeItemNoUpdate(0));
                UUID townId = townInterface.getTownId();
                if (townId != null) {
                    TownManager townManager = TownManager.get(serverLevel);
                    Town town = townManager.getTown(townId);
                    if (town != null) {
                        for (ItemStack stack : drainBufferStacks(town.getPaymentBoard().getBufferStorageSlots())) {
                            Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack);
                        }
                    }
                    townInterface.releasePlatformsForRemovedTown(serverLevel);
                    // While the town still exists, so its escrow can be settled
                    ContractBoard.get(serverLevel).cancelContractsForTown(townId);
                    townManager.removeTown(serverLevel, townId);
                }
            }
            super.onRemove(state, level, pos, newState, isMoving);
        }
    }

    /** Drains every non-empty stack from a town's Payment Board buffer so it can be dropped on block removal. */
    static List<ItemStack> drainBufferStacks(SlotBasedStorage buffer) {
        List<ItemStack> drained = new ArrayList<>();
        if (buffer == null) {
            return drained;
        }
        for (int i = 0; i < buffer.getSlotCount(); i++) {
            ItemStack stack = buffer.getSlot(i);
            if (!stack.isEmpty()) {
                drained.add(stack.copy());
                buffer.clearSlot(i);
            }
        }
        return drained;
    }

    /** One burst of the path particles used when a player has just selected a platform or the town. */
    public static void spawnIndicator(ServerLevel level, com.quackers29.businesscraft.platform.Platform platform) {
        if (level == null || platform == null || !platform.isComplete()) {
            return;
        }
        BlockPos startPos = McCoords.pos(platform.getStartPos());
        BlockPos endPos = McCoords.pos(platform.getEndPos());
        int startX = startPos.getX();
        int startY = startPos.getY();
        int startZ = startPos.getZ();
        int endX = endPos.getX();
        int endY = endPos.getY();
        int endZ = endPos.getZ();
        int dx = endX - startX;
        int dy = endY - startY;
        int dz = endZ - startZ;
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        int steps = (int) Math.max(1, Math.ceil(length));
        for (int i = 0; i <= steps; i++) {
            double t = (steps == 0) ? 0 : (double) i / steps;
            double x = startX + dx * t;
            double y = startY + dy * t + 1.0;
            double z = startZ + dz * t;
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, x + 0.5, y, z + 0.5, 5, 0.2, 0.2, 0.2, 0.0);
        }
        spawnSearchRadiusParticles(level, startPos, endPos, platform.getSearchRadius());
    }

    private static void spawnSearchRadiusParticles(ServerLevel level, BlockPos startPos, BlockPos endPos, int radius) {
        int startX = startPos.getX();
        int startY = startPos.getY();
        int startZ = startPos.getZ();
        int endX = endPos.getX();
        int endY = endPos.getY();
        int endZ = endPos.getZ();

        int minX = Math.min(startX, endX) - radius;
        int minZ = Math.min(startZ, endZ) - radius;
        int maxX = Math.max(startX, endX) + radius;
        int maxZ = Math.max(startZ, endZ) + radius;

        double particleY = Math.min(startY, endY) + 1.0;

        int perimeterLength = 2 * (maxX - minX + maxZ - minZ);
        int totalPoints = Math.min(200, Math.max(32, perimeterLength / 2));

        int pointsPerSide = totalPoints / 4;

        for (int i = 0; i < pointsPerSide; i++) {
            double t = (double) i / (pointsPerSide - 1);
            double x = minX + t * (maxX - minX);
            level.sendParticles(
                    ParticleTypes.FLAME,
                    x,
                    particleY,
                    minZ,
                    1,
                    0.0, 0.0, 0.0,
                    0.0);
        }

        for (int i = 0; i < pointsPerSide; i++) {
            double t = (double) i / (pointsPerSide - 1);
            double z = minZ + t * (maxZ - minZ);
            level.sendParticles(
                    ParticleTypes.FLAME,
                    maxX,
                    particleY,
                    z,
                    1,
                    0.0, 0.0, 0.0,
                    0.0);
        }

        for (int i = 0; i < pointsPerSide; i++) {
            double t = (double) i / (pointsPerSide - 1);
            double x = maxX - t * (maxX - minX);
            level.sendParticles(
                    ParticleTypes.FLAME,
                    x,
                    particleY,
                    maxZ,
                    1,
                    0.0, 0.0, 0.0,
                    0.0);
        }

        for (int i = 0; i < pointsPerSide; i++) {
            double t = (double) i / (pointsPerSide - 1);
            double z = maxZ - t * (maxZ - minZ);
            level.sendParticles(
                    ParticleTypes.FLAME,
                    minX,
                    particleY,
                    z,
                    1,
                    0.0, 0.0, 0.0,
                    0.0);
        }
    }

    // === Config-driven Town Interface hardness / safety ===

    @Override
    public float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        if (!GeneralConfig.get().craftableTownInterface && !player.isCreative()) {
            return 0.0F; // Nearly indestructible in survival when config is false
        }
        return super.getDestroyProgress(state, player, level, pos);
    }

    @Override
    public float getExplosionResistance() {
        if (!GeneralConfig.get().craftableTownInterface) {
            return 3600000.0F; // Bedrock-level resistance when not craftable
        }
        return super.getExplosionResistance();
    }

    @Override
    public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state, @Nullable BlockEntity blockEntity, ItemStack tool) {
        if (GeneralConfig.get().craftableTownInterface || player.isCreative()) {
            super.playerDestroy(level, player, pos, state, blockEntity, tool);
        }
        // When config is false and player is not creative: do nothing (no drop)
    }
}

package com.quackers29.businesscraft.forge.capability;

import com.quackers29.businesscraft.block.entity.TownInterfaceEntity;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.wrapper.SidedInvWrapper;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Exposes the Town Centre's {@link WorldlyContainer} to Forge hoppers and pipes. The container's
 * own face rules decide what goes in and out: the claim buffer from below, the input slot from
 * every other side.
 */
public class TownInterfaceItemCapability implements ICapabilityProvider {
    private final LazyOptional<IItemHandler> below;
    private final LazyOptional<IItemHandler> elsewhere;

    /** The container is not touched until a handler is first used: it may still be constructing. */
    public TownInterfaceItemCapability(WorldlyContainer container) {
        this.below = LazyOptional.of(() -> new SidedInvWrapper(container, Direction.DOWN));
        this.elsewhere = LazyOptional.of(() -> new SidedInvWrapper(container, Direction.UP));
    }

    @Override
    public <T> @NotNull LazyOptional<T> getCapability(@NotNull Capability<T> capability, @Nullable Direction side) {
        return ForgeCapabilities.ITEM_HANDLER.orEmpty(capability, handlerFor(side));
    }

    /** The item handler for a face; {@code null} means no particular side. */
    LazyOptional<IItemHandler> handlerFor(@Nullable Direction side) {
        return side == Direction.DOWN ? below : elsewhere;
    }

    public void invalidate() {
        below.invalidate();
        elsewhere.invalidate();
    }

    @Mod.EventBusSubscriber(modid = "businesscraft", bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static final class Registration {
        private Registration() {
        }

        @SubscribeEvent
        public static void attach(AttachCapabilitiesEvent<BlockEntity> event) {
            if (event.getObject() instanceof TownInterfaceEntity town) {
                TownInterfaceItemCapability provider = new TownInterfaceItemCapability(town);
                event.addCapability(new ResourceLocation("businesscraft", "town_interface_items"), provider);
                event.addListener(provider::invalidate);
            }
        }
    }
}

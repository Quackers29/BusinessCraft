package com.quackers29.businesscraft.util;

import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.config.GeneralConfig;
import com.quackers29.businesscraft.testutil.VanillaRegistryExtension;
import org.junit.jupiter.api.extension.ExtendWith;
import com.quackers29.businesscraft.mc.McIds;
import com.quackers29.businesscraft.block.PlacementRefund;
import com.quackers29.businesscraft.contract.ContractBoard;
import com.quackers29.businesscraft.network.PlayerItemExchange;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.SimpleItemHandlers;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.data.RewardEntry;
import com.quackers29.businesscraft.town.data.RewardSource;
import com.quackers29.businesscraft.town.data.TownBufferManager;
import com.quackers29.businesscraft.town.data.TownPaymentBoard;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Phase 2 Group A (item loss and duplication) and B6 (slot 0 cargo) regression tests.
 * Test names carry the plan item id (A1..A5, B6).
 */
@ExtendWith(VanillaRegistryExtension.class)
class ItemSafetyRegressionTest {

    private static final UUID TOWN_A = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID TOWN_B = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    private static int total(List<ItemStack> stacks) {
        int sum = 0;
        for (ItemStack s : stacks) {
            sum += s.getCount();
        }
        return sum;
    }

    // --- A1: overstacked counts must survive the signed-byte Count ---

    @Test
    void A1_splitter_breaksOversizedCountsIntoPersistableStacks() {
        List<ItemStack> stacks = ItemStackSplitter.split(new ItemStack(Items.EMERALD), 320);

        assertEquals(320, total(stacks));
        assertEquals(64, stacks.get(0).getMaxStackSize());
        for (ItemStack s : stacks) {
            assertTrue(s.getCount() <= s.getMaxStackSize());
        }
        assertEquals(5, stacks.size());
    }

    @Test
    void A1_rewardEntry_keepsEveryItemOfAnOverstackedRewardAcrossSaveAndLoad() {
        ItemStack big = new ItemStack(Items.EMERALD, 320); // would wrap to 64 as a signed byte
        RewardEntry entry = new RewardEntry(RewardSource.OTHER, List.of(big), "ALL");

        RewardEntry loaded = RewardEntry.fromNBT(entry.toNBT());

        assertNotNull(loaded);
        assertEquals(320, total(loaded.getRewards()));
    }

    @Test
    void A1_rewardEntry_stacksBetween128And255DoNotVanish() {
        RewardEntry entry = new RewardEntry(RewardSource.OTHER, List.of(new ItemStack(Items.EMERALD, 200)), "ALL");

        RewardEntry loaded = RewardEntry.fromNBT(entry.toNBT());

        assertEquals(200, total(loaded.getRewards()));
    }

    @Test
    void A1_contractCargo_isSplitIntoValidStacksAndKeepsItsContractData() {
        UUID contractId = UUID.randomUUID();
        List<ItemStack> cargo = ContractItemHelper.createContractItems(
                "phase2_unregistered_resource", 320, contractId, TOWN_B, "Dest", "Src");

        assertEquals(320, total(cargo));
        for (ItemStack s : cargo) {
            assertTrue(s.getCount() <= s.getMaxStackSize());
            assertTrue(ContractItemHelper.matchesContract(s, contractId));
        }
        // and the whole cargo survives a payment board round trip
        RewardEntry loaded = RewardEntry.fromNBT(
                new RewardEntry(RewardSource.COURIER_PICKUP, cargo, "ALL").toNBT());
        assertEquals(320, total(loaded.getRewards()));
    }

    // --- A2: rejected placement must not duplicate the block ---

    @Test
    void A2_rejectedPlacement_growsTheHandStackByExactlyOne() {
        ItemStack hand = new ItemStack(Items.STONE, 3); // vanilla shrinks it to 3 after a 4 -> placed

        PlacementRefund.refund(false, hand);

        assertEquals(4, hand.getCount(), "the placed block is returned once: N, not 2N-1");
    }

    @Test
    void A2_rejectedPlacement_inCreativeLeavesTheStackAlone() {
        ItemStack hand = new ItemStack(Items.STONE, 3);

        PlacementRefund.refund(true, hand);

        assertEquals(3, hand.getCount());
    }

    // --- A3: removeFromBuffer is atomic ---

    @Test
    void A3_removeFromBuffer_failureDoesNotDestroyItems() {
        TownPaymentBoard board = new TownPaymentBoard();
        assertTrue(board.addToBuffer(McIds.id(Items.IRON_INGOT), 10));

        assertFalse(board.removeFromBuffer(McIds.id(Items.IRON_INGOT), 20));

        assertEquals(10L, board.getBufferStorage().get(McIds.id(Items.IRON_INGOT)), "a failed removal must not void items");
    }

    @Test
    void A3_removeFromBuffer_successRemovesExactlyTheRequestedCount() {
        TownPaymentBoard board = new TownPaymentBoard();
        board.addToBuffer(McIds.id(Items.IRON_INGOT), 100);

        assertTrue(board.removeFromBuffer(McIds.id(Items.IRON_INGOT), 70));

        assertEquals(30L, board.getBufferStorage().get(McIds.id(Items.IRON_INGOT)));
    }

    // --- A4: buffer sync marks the town dirty ---

    @Test
    void A4_bufferSync_marksTownDirtyWhenSlotsChange() {
        var savedHandlers = PlatformAccess.itemHandlers;
        PlatformAccess.itemHandlers = new SimpleItemHandlers();
        try {
        GeneralConfig.get().defaultStartingPopulation = Math.max(1, GeneralConfig.get().defaultStartingPopulation);
        Town town = new Town(UUID.randomUUID(), new BlockPos(0, 64, 0), "Dirty");
        TownBufferManager manager = new TownBufferManager(() -> town, () -> { }, t -> { });
        SimpleContainer hopperView = (SimpleContainer) manager.getBufferHandler();
        int before = town.getRevision();

        hopperView.setItem(2, new ItemStack(Items.EMERALD, 5));

        assertTrue(town.getRevision() > before, "town must be marked dirty so the buffer is saved");
        assertEquals(5, town.getPaymentBoard().getBufferStorageSlots().getSlot(2).getCount());
        } finally {
            PlatformAccess.itemHandlers = savedHandlers;
        }
    }

    @Test
    void A4_bufferSync_unchangedSlotsDoNotDirtyTheTown() {
        var savedHandlers = PlatformAccess.itemHandlers;
        PlatformAccess.itemHandlers = new SimpleItemHandlers();
        try {
        Town town = new Town(UUID.randomUUID(), new BlockPos(0, 64, 0), "Clean");
        TownBufferManager manager = new TownBufferManager(() -> town, () -> { }, t -> { });
        SimpleContainer hopperView = (SimpleContainer) manager.getBufferHandler();
        int before = town.getRevision();

        hopperView.setItem(0, hopperView.getItem(0).copy());
        hopperView.setItem(5, ItemStack.EMPTY);

        assertEquals(before, town.getRevision());
        } finally {
            PlatformAccess.itemHandlers = savedHandlers;
        }
    }

    // --- A5: NBT and durability are preserved ---

    @Test
    void A5_bufferOverflow_keepsContractTagsAndEnchantments() {
        TownPaymentBoard board = new TownPaymentBoard();
        ItemStack tagged = new ItemStack(Items.DIAMOND_PICKAXE);
        tagged.enchant(Enchantments.UNBREAKING, 3);
        tagged.setDamageValue(40);

        assertTrue(board.addStackToBuffer(tagged));

        ItemStack stored = board.getBufferStorageSlots().getSlot(0);
        assertTrue(ItemStack.isSameItemSameTags(tagged, stored), "overflow must not strip NBT");
        assertEquals(40, stored.getDamageValue());
    }

    @Test
    void A5_exchange_ignoresDamagedAndEnchantedItemsWhenTakingPlainResources() {
        ItemStack damaged = new ItemStack(Items.IRON_PICKAXE);
        damaged.setDamageValue(100);
        ItemStack enchanted = new ItemStack(Items.IRON_PICKAXE);
        enchanted.enchant(Enchantments.SHARPNESS, 1);
        List<ItemStack> stacks = new ArrayList<>(List.of(damaged, enchanted));

        assertFalse(PlayerItemExchange.tryTakeFrom(stacks, Items.IRON_PICKAXE, 1));

        assertEquals(1, damaged.getCount());
        assertEquals(1, enchanted.getCount());
    }

    @Test
    void A5_exchange_stillTakesPlainStacks() {
        ItemStack plain = new ItemStack(Items.IRON_PICKAXE);
        ItemStack damaged = new ItemStack(Items.IRON_PICKAXE);
        damaged.setDamageValue(100);
        List<ItemStack> stacks = new ArrayList<>(List.of(damaged, plain));

        assertTrue(PlayerItemExchange.tryTakeFrom(stacks, Items.IRON_PICKAXE, 1));

        assertTrue(plain.isEmpty());
        assertEquals(1, damaged.getCount(), "the damaged tool is left for the player");
    }

    @Test
    void A5_exchange_neverConsumesContractCargo() {
        ItemStack cargo = ContractItemHelper.createContractItems(
                "phase2_unregistered_resource", 4, UUID.randomUUID(), TOWN_B, "Dest", "Src").get(0);
        List<ItemStack> stacks = new ArrayList<>(List.of(cargo));

        assertFalse(PlayerItemExchange.tryTakeFrom(stacks, cargo.getItem(), 1));
        assertEquals(4, cargo.getCount());
    }

    // --- B6: slot 0 must not swallow cargo meant for another town ---

    private static ItemStack cargoFor(UUID destination) {
        return ContractItemHelper.createContractItems(
                "phase2_unregistered_resource", 4, UUID.randomUUID(), destination, "Dest", "Src").get(0);
    }

    @Test
    void B6_cargoForAnotherTown_isRejectedAndLeftIntact() {
        ItemStack cargo = cargoFor(TOWN_B);

        assertEquals(ContractItemHelper.SlotAction.REJECT, ContractItemHelper.slotActionFor(cargo, TOWN_A));
        assertEquals(4, cargo.getCount());
    }

    @Test
    void B6_cargoForThisTown_isDelivered() {
        assertEquals(ContractItemHelper.SlotAction.DELIVER,
                ContractItemHelper.slotActionFor(cargoFor(TOWN_A), TOWN_A));
    }

    @Test
    void B6_malformedCargoWithoutDestination_isRejected() {
        ItemStack stack = new ItemStack(Items.PAPER);
        CompoundTag tag = stack.getOrCreateTag();
        tag.putBoolean("isContractItem", true);
        tag.put("contractData", new CompoundTag());

        assertEquals(ContractItemHelper.SlotAction.REJECT, ContractItemHelper.slotActionFor(stack, TOWN_A));
    }

    @Test
    void B6_plainItems_areStillDepositedAsResources() {
        assertEquals(ContractItemHelper.SlotAction.NOT_CONTRACT,
                ContractItemHelper.slotActionFor(new ItemStack(Items.IRON_INGOT, 5), TOWN_A));
    }

    @Test
    void B6_unknownContract_rejectsTheDeliveryStep() {
        ContractBoard board = ContractBoard.headless(id -> null);

        assertFalse(board.processCourierDelivery(UUID.randomUUID(), 1L));
    }
}

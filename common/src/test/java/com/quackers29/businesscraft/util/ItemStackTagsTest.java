package com.quackers29.businesscraft.util;

import com.quackers29.businesscraft.testutil.McBootstrap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ItemStackTagsTest {

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @Test
    void plainStack_hasNoData_andReadsAreEmptyWithoutCreatingATag() {
        ItemStack stack = new ItemStack(Items.BREAD);
        assertFalse(ItemStackTags.hasData(stack));
        assertTrue(ItemStackTags.hasNoDataBesidesDamage(stack));
        assertFalse(ItemStackTags.getBoolean(stack, "flag"));
        assertTrue(ItemStackTags.getCompound(stack, "nested").isEmpty());
        assertFalse(ItemStackTags.hasData(stack));
    }

    @Test
    void damageCounterAlone_countsAsDataButNotBeyondDamage() {
        ItemStack tool = new ItemStack(Items.IRON_PICKAXE);
        assertTrue(ItemStackTags.hasData(tool));
        assertTrue(ItemStackTags.hasNoDataBesidesDamage(tool));
        ItemStackTags.updateData(tool, data -> data.putBoolean("flag", true));
        assertFalse(ItemStackTags.hasNoDataBesidesDamage(tool));
    }

    @Test
    void updateData_isReadBack_andReadsReturnCopies() {
        ItemStack stack = new ItemStack(Items.PAPER);
        ItemStackTags.updateData(stack, data -> {
            CompoundTag nested = new CompoundTag();
            nested.putString("name", "kept");
            data.put("nested", nested);
            data.putBoolean("flag", true);
        });
        assertTrue(ItemStackTags.getBoolean(stack, "flag"));

        ItemStackTags.getCompound(stack, "nested").putString("name", "changed");

        assertEquals("kept", ItemStackTags.getCompound(stack, "nested").getString("name"));
    }

    @Test
    void setLore_writesOneJsonLinePerComponent_andKeepsTheName() {
        ItemStack stack = new ItemStack(Items.PAPER);
        stack.setHoverName(Component.literal("Ticket"));
        ItemStackTags.setLore(stack, List.of(Component.literal("first"), Component.literal("second")));

        var lore = stack.getTag().getCompound("display").getList("Lore", Tag.TAG_STRING);
        assertEquals(2, lore.size());
        assertEquals("second", Component.Serializer.fromJson(lore.getString(1)).getString());
        assertEquals("Ticket", stack.getHoverName().getString());
    }

    @Test
    void isSameItemSameData_ignoresCountButNotData() {
        ItemStack one = new ItemStack(Items.PAPER, 1);
        ItemStack many = new ItemStack(Items.PAPER, 5);
        assertTrue(ItemStackTags.isSameItemSameData(one, many));
        ItemStackTags.updateData(many, data -> data.putBoolean("flag", true));
        assertFalse(ItemStackTags.isSameItemSameData(one, many));
    }

    @Test
    void saveThenLoad_roundTripsItemCountAndData() {
        ItemStack stack = new ItemStack(Items.PAPER, 7);
        ItemStackTags.updateData(stack, data -> data.putBoolean("flag", true));

        ItemStack loaded = ItemStackTags.load(ItemStackTags.save(stack, new CompoundTag()));

        assertEquals(7, loaded.getCount());
        assertTrue(ItemStack.matches(stack, loaded));
        assertTrue(ItemStackTags.load(new CompoundTag()).isEmpty());
    }
}

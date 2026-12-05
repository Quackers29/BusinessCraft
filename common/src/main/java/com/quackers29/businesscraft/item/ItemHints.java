package com.quackers29.businesscraft.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Grey hover lines that say what a BusinessCraft item is for. Each item has numbered
 * translation keys {@code tooltip.businesscraft.<id>.1}, {@code .2}, ...
 */
public final class ItemHints {
    /** Hint line counts per item id; the lang file must have exactly these keys. */
    public static final int TOWN_INTERFACE_LINES = 2;
    public static final int PLATFORM_INTERFACE_LINES = 2;
    public static final int CONDUCTOR_CLIPBOARD_LINES = 1;

    private ItemHints() {
    }

    /** Appends {@code lines} grey lines for {@code id} from the lang file. */
    public static void append(List<Component> tooltip, String id, int lines) {
        for (int i = 1; i <= lines; i++) {
            tooltip.add(Component.translatable(key(id, i)).withStyle(ChatFormatting.GRAY));
        }
    }

    /** The translation key of hint line {@code line} (from 1) for item {@code id}. */
    public static String key(String id, int line) {
        return "tooltip.businesscraft." + id + "." + line;
    }
}

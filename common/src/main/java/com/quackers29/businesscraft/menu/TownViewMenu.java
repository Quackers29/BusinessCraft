package com.quackers29.businesscraft.menu;

import net.minecraft.core.BlockPos;

/** An open menu that makes its player a viewer of one town: only viewers receive its view-models. */
public interface TownViewMenu {
    /** The Town Centre being viewed, or null when this side of the menu does not know it. */
    BlockPos getViewedTownPos();
}

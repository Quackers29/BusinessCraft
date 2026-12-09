package com.quackers29.businesscraft.economy;

/**
 * One graphable line: its id ({@code stat:*}, {@code stock:<id>} or {@code price:<id>}), tab,
 * name, icon item id, unit label, whether it has a global line, and whether zero is a real value.
 */
public record GraphMetric(
        String id,
        GraphCategory category,
        String displayName,
        String iconItemId,
        String unitLabel,
        boolean hasGlobal,
        boolean allowZero) {

    public GraphMetric {
        id = id != null ? id : "";
        category = category != null ? category : GraphCategory.STATS;
        displayName = displayName != null ? displayName : id;
        iconItemId = iconItemId != null ? iconItemId : "";
        unitLabel = unitLabel != null ? unitLabel : "";
    }
}

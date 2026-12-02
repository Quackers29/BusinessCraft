package com.quackers29.businesscraft.ui.util;

/** Page arithmetic for server-paged lists. Pages are zero based. */
public final class Pagination {
    private Pagination() {
    }

    /** At least 1, so an empty list still has a page to show. */
    public static int pageCount(int totalCount, int pageSize) {
        int size = Math.max(1, pageSize);
        return Math.max(1, (Math.max(0, totalCount) + size - 1) / size);
    }

    public static int clampPage(int page, int totalCount, int pageSize) {
        return Math.max(0, Math.min(page, pageCount(totalCount, pageSize) - 1));
    }
}

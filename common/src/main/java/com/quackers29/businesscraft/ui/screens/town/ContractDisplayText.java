package com.quackers29.businesscraft.ui.screens.town;

/** Text handling for the contract detail screen that must survive empty or malformed server strings. */
final class ContractDisplayText {
    private ContractDisplayText() {
    }

    static String capitalise(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        return text.substring(0, 1).toUpperCase() + text.substring(1);
    }

    /** True for a "delivered/total" progress string whose two halves match. */
    static boolean isProgressComplete(String progress) {
        if (progress == null) {
            return false;
        }
        String[] parts = progress.split("/");
        return parts.length == 2 && parts[0].trim().equals(parts[1].trim());
    }
}

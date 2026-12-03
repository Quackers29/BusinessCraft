package com.quackers29.businesscraft.town.viewmodel;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** SERVER-SIDE ONLY wording shared by the view-model builders. */
final class ViewModelText {
    private ViewModelText() {
    }

    /** "iron_ingot" becomes "Iron Ingot"; short town statistic ids are spelled out. */
    static String name(String id) {
        switch (id) {
            case "wu":
                return "Work Units";
            case "wu_cap":
                return "Work Unit Cap";
            case "pop":
                return "Population";
            case "pop_cap":
                return "Population Cap";
            default:
                break;
        }
        StringBuilder sb = new StringBuilder();
        for (String part : id.split("_")) {
            if (part.isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(part.substring(0, 1).toUpperCase(java.util.Locale.ROOT))
                    .append(part.substring(1).toLowerCase(java.util.Locale.ROOT));
        }
        return sb.toString();
    }

    /** A quantity with no trailing zeros; small amounts and rates keep enough digits to show. */
    static String amount(float value) {
        float size = Math.abs(value);
        if (size >= 1_000_000f) {
            return decimals(value / 1_000_000f, 1) + "M";
        }
        if (size >= 1000f) {
            return decimals(value / 1000f, 1) + "K";
        }
        if (size > 0f && size < 0.00005f) {
            return value > 0 ? "<0.0001" : ">-0.0001";
        }
        return decimals(value, size >= 0.1f ? 2 : 4);
    }

    private static String decimals(float value, int places) {
        BigDecimal rounded = new BigDecimal(Float.toString(value)).setScale(places, RoundingMode.HALF_UP);
        return rounded.signum() == 0 ? "0" : rounded.stripTrailingZeros().toPlainString();
    }

    /** Real time as minutes and seconds, such as "20 min", "1 min 30 sec" or "0.5 sec". */
    static String duration(float minutes) {
        float seconds = minutes * 60f;
        if (seconds < 9.95f) {
            return decimals(seconds, 1) + " sec";
        }
        long whole = Math.round(seconds);
        long min = whole / 60;
        long sec = whole % 60;
        if (min == 0) {
            return sec + " sec";
        }
        return sec == 0 ? min + " min" : min + " min " + sec + " sec";
    }
}

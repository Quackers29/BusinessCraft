package com.quackers29.businesscraft.ui.theme;

/**
 * Single palette, spacing scale, and control sizes for BusinessCraft screens.
 * Screens read these constants. They do not keep a second copy of the hex values.
 */
public final class UiTheme {
    private UiTheme() {
    }

    public static final int PANEL = 0xF014161C;
    public static final int BORDER = 0xFFD7B56D;
    public static final int SECTION = 0xFF1A1F2A;
    public static final int TEXT = 0xFFFFFFFF;
    public static final int MUTED = 0xFFC2C6CE;
    public static final int GOLD = 0xFFFFD56A;
    public static final int AQUA = 0xFF8FDBFF;
    public static final int ON_BG = 0xFF8FDB9A;
    public static final int ON_FG = 0xFF102816;
    public static final int OFF_BG = 0xFFF0A3A3;
    public static final int OFF_FG = 0xFF3A1216;
    public static final int ON_BG_HOVER = 0xFFB4EBBC;
    public static final int DARK_TEXT = 0xFF14161C;
    public static final int BUTTON = 0xFF2C3342;
    public static final int BUTTON_HOVER = 0xFF3C4A62;
    public static final int BUTTON_DISABLED = 0xFF242830;
    public static final int BUTTON_DISABLED_TEXT = 0xFF8A909A;
    public static final int LINE = 0xFF3A404C;
    public static final int OVERLAY = 0xB0000000;
    public static final int ROW = 0xFF181C24;
    public static final int ROW_ALT = 0xFF1E2430;
    public static final int ROW_HOVER = 0xFF252D3D;
    public static final int ROW_SELECTED = 0xFF2D3A52;
    public static final int TRACK = 0xFF2A3140;

    public static final int GRAPH_BG = 0xFF10131A;
    public static final int GRAPH_GRID = 0xFF252C3A;
    public static final int GRAPH_GLOBAL = AQUA;
    public static final int GRAPH_TOWN = GOLD;
    public static final int GRAPH_GUIDE = 0xFF7B8599;
    /** Distinct colors for other towns' series on the market graph (avoiding GRAPH_GLOBAL aqua and GRAPH_TOWN gold). */
    public static final int[] GRAPH_OTHER_TOWNS = {
            0xFF7ED99A, // mint green
            0xFFF28B82, // coral
            0xFFC59BFF, // lavender
            0xFFFFAD66, // peach
            0xFFF48FB1, // rose pink
            0xFF5CD6C8, // teal
            0xFF90A4F8, // periwinkle
            0xFFB8E06B, // lime
    };

    public static int graphOtherTownColor(int index) {
        int len = GRAPH_OTHER_TOWNS.length;
        return GRAPH_OTHER_TOWNS[((index % len) + len) % len];
    }

    public static final int SPACE_1 = 4;
    public static final int SPACE_2 = 8;
    public static final int SPACE_3 = 12;
    public static final int SPACE_4 = 16;

    public static final int BUTTON_HEIGHT = 20;
    public static final int BUTTON_HEIGHT_COMPACT = 16;
    public static final int BUTTON_PAD_X = 16;
    public static final int BACK_SIZE = 20;
    public static final int TOGGLE_WIDTH = 64;
    public static final int TOGGLE_HEIGHT = 18;
    public static final int SCROLLBAR = 3;

    /**
     * The legible label colour for a fill. Translucent fills are judged as they appear over the panel.
     */
    public static int textOn(int background) {
        if (background == ON_BG || background == ON_BG_HOVER) {
            return ON_FG;
        }
        if (background == OFF_BG) {
            return OFF_FG;
        }
        return contrast(DARK_TEXT, background) > contrast(TEXT, background) ? DARK_TEXT : TEXT;
    }

    /** WCAG contrast ratio of an opaque text colour on a fill drawn over the panel. */
    public static double contrast(int text, int background) {
        double a = luminance(text, 1.0);
        double b = luminance(background, ((background >>> 24) & 0xFF) / 255.0);
        return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
    }

    private static double luminance(int color, double alpha) {
        double r = linear(((color >> 16) & 0xFF) * alpha + ((PANEL >> 16) & 0xFF) * (1 - alpha));
        double g = linear(((color >> 8) & 0xFF) * alpha + ((PANEL >> 8) & 0xFF) * (1 - alpha));
        double b = linear((color & 0xFF) * alpha + (PANEL & 0xFF) * (1 - alpha));
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    private static double linear(double channel) {
        double c = channel / 255.0;
        return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    public static int buttonWidth(int textWidth) {
        return Math.max(BACK_SIZE, textWidth + BUTTON_PAD_X);
    }

    public static int buttonHeight(int panelHeight) {
        return panelHeight > 0 && panelHeight < 250 ? BUTTON_HEIGHT_COMPACT : BUTTON_HEIGHT;
    }
}

package io.hojobul.autokeybind.ui;

import net.minecraft.client.gui.Font;

final class UiText {
    static final int WHITE = 0xFFFFFFFF;
    static final int GRAY = 0xFFAAAAAA;
    static final int GREEN = 0xFF55FF55;
    static final int YELLOW = 0xFFFFFF55;
    static final int ORANGE = 0xFFFFAA00;
    static final int RED = 0xFFFF5555;

    private UiText() {}

    /** Shortens text with an ellipsis so it fits into maxWidth pixels. */
    static String fit(Font font, String text, int maxWidth) {
        if (maxWidth <= 0) return "";
        if (font.width(text) <= maxWidth) return text;
        String ellipsis = "…";
        int end = text.length();
        while (end > 0 && font.width(text.substring(0, end) + ellipsis) > maxWidth) end--;
        return text.substring(0, end) + ellipsis;
    }
}

package dev.spring.rpm;

/** A colour chosen in the settings repaints every theme; 0 keeps the themes as designed. */
final class Palette {
    static final String[] NAMES = {"Как в теме", "Жёлтый", "Красный", "Серый", "Зелёный", "Чёрный", "Голубой", "Фиолетовый"};
    static final int[] ACCENT = {0, 0xFFB8860B, 0xFFC93535, 0xFF6E6E76, 0xFF2E9E4F, 0xFF34343A, 0xFF0E8FB5, 0xFF7C4DDB};
    private static final int[] TOP = {0, 0xE8332A08, 0xE8381012, 0xE826262A, 0xE80E2E18, 0xF2050506, 0xE8092A38, 0xE8200E38};
    private static final int[] BOTTOM = {0, 0xF0604C0A, 0xF0641A1E, 0xF045454B, 0xF0185228, 0xF4151518, 0xF00E4C62, 0xF0381A60};

    private static final PackScreen.Theme[] ORIGINAL = PackScreen.THEMES.clone();
    private static final int[] ORIGINAL_BOTTOM = PackScreen.PANEL_BOTTOM.clone();

    private static boolean picked;

    static boolean picked() {
        return picked;
    }

    private static int shade(int rgb, int percent) {
        int r = (rgb >> 16 & 0xFF) * percent / 100;
        int g = (rgb >> 8 & 0xFF) * percent / 100;
        int b = (rgb & 0xFF) * percent / 100;
        return r << 16 | g << 8 | b;
    }

    /** Bright colour at a point of the rainbow, hue from 0 to 1. */
    static int rainbow(double hue) {
        int rgb = 0;
        for (int offset : new int[] {0, 4, 2}) {
            double k = Math.abs((hue * 6 + offset) % 6 - 3) - 1;
            rgb = rgb << 8 | (int) (80 + 175 * Math.clamp(k, 0.0, 1.0));
        }
        return rgb;
    }

    static void apply(Config config) {
        boolean own = config.color < 0;
        int c = own ? 0 : Math.floorMod(config.color, NAMES.length);
        picked = own || c != 0;
        int accent = 0xFF000000 | config.custom;
        // the window takes a deep shade of the chosen colour
        int top = 0xE8000000 | shade(config.custom, 22);
        int bottom = 0xF0000000 | shade(config.custom, 40);
        for (int i = 0; i < ORIGINAL.length; i++) {
            PackScreen.Theme t = ORIGINAL[i];
            PackScreen.THEMES[i] = own ? new PackScreen.Theme(t.name(), top, 0x28FFFFFF, accent, 0xFFFFFFFF)
                    : c == 0 ? t
                    : new PackScreen.Theme(t.name(), TOP[c], 0x28FFFFFF, ACCENT[c], 0xFFFFFFFF);
            PackScreen.PANEL_BOTTOM[i] = own ? bottom : c == 0 ? ORIGINAL_BOTTOM[i] : BOTTOM[c];
        }
    }
}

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

    static void apply(Config config) {
        int c = Math.floorMod(config.color, NAMES.length);
        picked = c != 0;
        for (int i = 0; i < ORIGINAL.length; i++) {
            PackScreen.Theme t = ORIGINAL[i];
            PackScreen.THEMES[i] = c == 0 ? t
                    : new PackScreen.Theme(t.name(), TOP[c], 0x28FFFFFF, ACCENT[c], 0xFFFFFFFF);
            PackScreen.PANEL_BOTTOM[i] = c == 0 ? ORIGINAL_BOTTOM[i] : BOTTOM[c];
        }
    }
}

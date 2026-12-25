package org.telegram.messenger.ygram;

/** A visual layer over the current Telegram palette. Cached once, never read disk while drawing. */
public enum InterfaceStyle {
    TELEGRAM, MATERIAL;

    public static final String KEY = "ygram_interface_style";
    private static volatile InterfaceStyle active = TELEGRAM;

    public static InterfaceStyle resolve(String name) {
        if ("MATERIAL".equals(name)) return MATERIAL;
        return TELEGRAM;
    }

    public static void load(String name) { active = resolve(name); }
    public static InterfaceStyle current() { return active; }
    public static boolean material() { return active == MATERIAL; }

    public String flatKey() {
        return this == TELEGRAM ? YGramOption.FLAT.key :
                "ygram_material_flat";
    }

    public boolean flatDefault() { return this == MATERIAL; }
}

package org.telegram.messenger.ygram;

/** Device preferences. Initialized once by SharedConfig so drawing and scrolling never read preferences. */
public enum YGramOption {
    EXTRA_HAPTICS("extra_haptics", true),
    OUTGOING_REPLY("outgoing_reply", false),
    WIFI_ORIGINAL("wifi_original", false),
    HIDE_CAMERA_TILE("hide_camera_tile", false),
    RESUME_TOPIC("resume_topic", false),
    STARRED("experimental_starred", false),
    ACTIVITY("experimental_activity", false),
    TIMED_PHOTOS("experimental_timed_photos", false),
    SAVED_SWIPE("saved_swipe", false),
    FOLDER_TAGS("folder_tags", false),
    PREVIEW_HOLD("preview_hold", true),
    PRIVATE_TOOLS("private_tools", true),
    CIRCLE_PROFILE("circle_profile", false),
    FLAT("flat", false),
    QUICK_FORWARD("quick_forward", true),
    HIDE_FORWARD_NAME("hide_forward_name", true),
    MENU_STAR("menu_star", true),
    CONFIRM_VOICE("confirm_voice", true),
    HIDE_STORIES("hide_stories", false),
    FADE_STICKER_TIME("fade_sticker_time", true),
    PAUSE_VOICE_BACKGROUND("pause_voice_background", true),
    MENU_SELECT("menu_select", true),
    MENU_SAVE("menu_save", true),
    MENU_COPY_PHOTO("menu_copy_photo", true),
    MASK_PHONE("mask_phone", true),
    CONFIRM_CALL("confirm_call", true),
    SHOW_SECONDS("show_seconds", false),
    STOP_CHANNEL_JUMP("stop_channel_jump", false),
    STOP_VOICE_AUTOPLAY("stop_voice_autoplay", false),
    DISABLE_GREETING_TAP("disable_greeting_tap", true);

    public final String key;
    public final boolean defaultValue;
    private volatile boolean enabled;
    private static volatile boolean available;

    YGramOption(String key, boolean defaultValue) {
        this.key = "ygram_" + key;
        this.defaultValue = defaultValue;
    }

    public static boolean available() {
        return available;
    }

    public static void setAvailable(boolean value) {
        available = value;
    }

    public void set(boolean value) {
        enabled = value;
    }

    public boolean enabled() {
        return available && enabled;
    }

    public static boolean warmAccount(int slot, int selected, boolean activated) {
        return !available || activated || slot == selected;
    }

    public static int visualFlags(int flags, int glassMask) {
        return FLAT.enabled() ? flags & ~glassMask : flags;
    }

    public static int stickerPercent(int step) {
        return 60 + Math.max(0, Math.min(5, step)) * 10;
    }

    public static int downloadPercent(long done, long total) {
        if (total <= 0) return 0;
        return (int) Math.min(100, Math.max(0, done) * 100d / total);
    }

    public static boolean allowChannelPull(boolean isTopic) {
        return isTopic || !STOP_CHANNEL_JUMP.enabled();
    }

    public static boolean allowNextVoice(boolean currentIsVoice, boolean nextIsVoice) {
        return !STOP_VOICE_AUTOPLAY.enabled() || !(currentIsVoice || nextIsVoice);
    }
}

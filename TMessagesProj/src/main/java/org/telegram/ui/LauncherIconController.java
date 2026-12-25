package org.telegram.ui;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.R;

public class LauncherIconController {
    public static void tryFixLauncherIconIfNeeded() {
        for (LauncherIcon icon : LauncherIcon.values()) {
            if (isEnabled(icon)) {
                return;
            }
        }

        select(LauncherIcon.DEFAULT.getComponentName(ApplicationLoader.applicationContext));
    }

    public enum Accent {
        BLUE("DefaultIcon", R.drawable.icon_background_sa, R.string.Blue),
        RED("YGramRedIcon", R.drawable.ygram_accent_red, R.string.Red),
        YELLOW("YGramYellowIcon", R.drawable.ygram_accent_yellow, R.string.Yellow),
        GREEN("YGramGreenIcon", R.drawable.ygram_accent_green, R.string.Green),
        BLACK("YGramBlackIcon", R.drawable.ygram_accent_black, R.string.Black),
        PURPLE("YGramPurpleIcon", R.drawable.ygram_accent_purple, R.string.Purple);

        private final String alias;
        public final int background;
        public final int title;

        Accent(String alias, int background, int title) {
            this.alias = alias;
            this.background = background;
            this.title = title;
        }

        private ComponentName component(Context context) {
            return new ComponentName(context.getPackageName(), "org.telegram.messenger." + alias);
        }
    }

    private static ComponentName pending;

    private static void preview(ComponentName target) {
        Context ctx = ApplicationLoader.applicationContext;
        if (!ctx.getResources().getBoolean(R.bool.ygram_branding)) {
            select(target);
            return;
        }
        boolean first = pending == null;
        pending = target;
        if (first) android.widget.Toast.makeText(ctx, R.string.YGramIconPending, android.widget.Toast.LENGTH_SHORT).show();
    }

    // Some Android launchers remove the foreground task when its entry alias is disabled.
    public static void applyPending() {
        if (pending == null) return;
        ComponentName target = pending;
        pending = null;
        try {
            select(target);
        } catch (RuntimeException failure) {
            android.widget.Toast.makeText(ApplicationLoader.applicationContext, R.string.ErrorOccurred,
                    android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    private static boolean enabled(Context ctx, ComponentName name) {
        if (pending != null) return pending.equals(name);
        int state = ctx.getPackageManager().getComponentEnabledSetting(name);
        return state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && name.equals(LauncherIcon.DEFAULT.getComponentName(ctx));
    }

    public static Accent currentAccent() {
        Context ctx = ApplicationLoader.applicationContext;
        if (enabled(ctx, LauncherIcon.DEFAULT.getComponentName(ctx))) return Accent.BLUE;
        if (ctx.getResources().getBoolean(R.bool.ygram_branding)) {
            for (Accent accent : Accent.values()) {
                if (accent != Accent.BLUE && enabled(ctx, accent.component(ctx))) return accent;
            }
        }
        return null;
    }

    public static boolean isEnabled(LauncherIcon icon) {
        Context ctx = ApplicationLoader.applicationContext;
        return icon == LauncherIcon.DEFAULT ? currentAccent() != null : enabled(ctx, icon.getComponentName(ctx));
    }

    public static void setIcon(LauncherIcon icon) {
        preview(icon.getComponentName(ApplicationLoader.applicationContext));
    }

    public static void setAccent(Accent accent) {
        Context ctx = ApplicationLoader.applicationContext;
        if (ctx.getResources().getBoolean(R.bool.ygram_branding)) preview(accent.component(ctx));
    }

    private static void select(ComponentName target) {
        Context ctx = ApplicationLoader.applicationContext;
        PackageManager pm = ctx.getPackageManager();
        // Enable first so an interruption can never leave the app without a launcher.
        pm.setComponentEnabledSetting(target, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP);
        for (LauncherIcon icon : LauncherIcon.values()) disableOther(ctx, target, icon.getComponentName(ctx));
        if (ctx.getResources().getBoolean(R.bool.ygram_branding)) {
            for (Accent accent : Accent.values()) {
                if (accent != Accent.BLUE) disableOther(ctx, target, accent.component(ctx));
            }
        }
    }

    private static void disableOther(Context ctx, ComponentName target, ComponentName other) {
        if (!target.equals(other) && enabled(ctx, other)) {
            ctx.getPackageManager().setComponentEnabledSetting(other, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
        }
    }

    public enum LauncherIcon {
        DEFAULT("DefaultIcon", R.drawable.icon_background_sa, R.mipmap.icon_foreground_sa, R.string.AppIconDefault),
        VINTAGE("VintageIcon", R.drawable.icon_6_background_sa, R.mipmap.icon_6_foreground_sa, R.string.AppIconVintage),
        AQUA("AquaIcon", R.drawable.icon_4_background_sa, R.mipmap.icon_4_foreground_sa, R.string.AppIconAqua),
        PREMIUM("PremiumIcon", R.drawable.icon_3_background_sa, R.mipmap.icon_3_foreground_sa, R.string.AppIconPremium, true),
        TURBO("TurboIcon", R.drawable.icon_5_background_sa, R.mipmap.icon_5_foreground_sa, R.string.AppIconTurbo, true),
        NOX("NoxIcon", R.mipmap.icon_2_background_sa, R.mipmap.icon_2_foreground_sa, R.string.AppIconNox, true);

        public final String key;
        public final int background;
        public final int foreground;
        public final int title;
        public final boolean premium;

        private ComponentName componentName;

        public ComponentName getComponentName(Context ctx) {
            if (componentName == null) {
                componentName = new ComponentName(ctx.getPackageName(), "org.telegram.messenger." + key);
            }
            return componentName;
        }

        LauncherIcon(String key, int background, int foreground, int title) {
            this(key, background, foreground, title, false);
        }

        LauncherIcon(String key, int background, int foreground, int title, boolean premium) {
            this.key = key;
            this.background = background;
            this.foreground = foreground;
            this.title = title;
            this.premium = premium;
        }
    }
}

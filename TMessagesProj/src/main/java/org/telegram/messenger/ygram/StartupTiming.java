package org.telegram.messenger.ygram;

import android.os.SystemClock;
import android.view.View;
import org.telegram.messenger.ApplicationLoader;

/** Debug builds only. No identifiers or chat content. Time since process start, in milliseconds. */
public final class StartupTiming {
    private StartupTiming() {}
    private static volatile boolean done;
    public static void mark(String phase) {
        if (done || android.os.Build.VERSION.SDK_INT < 24 || ApplicationLoader.applicationContext == null
                || (ApplicationLoader.applicationContext.getApplicationInfo().flags &
                android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) == 0) return;
        android.util.Log.d("YGramBoot", phase + " " + (SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime()));
    }

    public static void firstFrame(View root) {
        if (done) return;
        root.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                root.getViewTreeObserver().removeOnPreDrawListener(this);
                mark("first-pre-draw");
                done = true;
                return true;
            }
        });
    }
}

package org.telegram.ui.ygram;

import android.os.Bundle;
import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;
import androidx.core.view.ViewCompat;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.DialogsActivity;
import org.telegram.ui.Components.FragmentFloatingButton;
import android.view.MotionEvent;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.Components.MediaActivity;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.SharedMediaLayout;
import org.telegram.ui.MainTabsActivity;
import org.telegram.utils.glass.source.GlassSourceRenderNode;

/** Same screen as Saved Messages > View as Chats, hosted in the main pager. */
public class SavedMessagesTab extends MediaActivity implements MainTabsActivity.TabFragmentDelegate {
    private static Bundle arguments() {
        Bundle args = new Bundle();
        args.putLong("dialog_id", UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId());
        args.putInt("type", TYPE_MEDIA);
        args.putInt("start_from", SharedMediaLayout.TAB_SAVED_DIALOGS);
        return args;
    }

    private final org.telegram.messenger.ygram.SavedTabCounts cachedTabs;

    public SavedMessagesTab(org.telegram.messenger.ygram.SavedTabCounts cachedTabs) {
        super(arguments(), null);
        this.cachedTabs = cachedTabs;
    }

    // Read only the existing category totals. Creating a full media preloader
    // here would start message downloads before the user visits Saved.
    public static void readCachedTabs(org.telegram.messenger.MessagesStorage storage, long owner,
            org.telegram.messenger.Utilities.Callback<org.telegram.messenger.ygram.SavedTabCounts> ready) {
        if (owner == 0) return;
        storage.getStorageQueue().postRunnable(() -> {
            int[] counts = new int[org.telegram.messenger.MediaDataController.MEDIA_TYPES_COUNT];
            java.util.Arrays.fill(counts, -1);
            try {
                org.telegram.SQLite.SQLiteCursor cursor = storage.getDatabase().queryFinalized(
                        "SELECT type, count FROM media_counts_v2 WHERE uid = ? AND old = 0", owner);
                try {
                    while (cursor.next()) {
                        int type = cursor.intValue(0);
                        if (type >= 0 && type < counts.length) counts[type] = cursor.intValue(1);
                    }
                } finally {
                    cursor.dispose();
                }
            } catch (Exception unavailable) {
                // Normal media loading remains authoritative on cache miss.
                return;
            }
            AndroidUtilities.runOnUIThread(() -> ready.run(
                    new org.telegram.messenger.ygram.SavedTabCounts(owner, counts)));
        });
    }

    public boolean seedTabs(long dialog, int[] media) {
        return cachedTabs != null && dialog == getUserConfig().getClientUserId() && cachedTabs.seed(dialog, media);
    }

    @Override public boolean onFragmentCreate() {
        long owner = getUserConfig().getClientUserId();
        if (owner == 0 || owner != getArguments().getLong("dialog_id")) return false;
        getMessagesController().getSavedMessagesController().preloadDialogs(false);
        return super.onFragmentCreate();
    }
    private FragmentFloatingButton compose;

    @Override public View createView(Context context) {
        FrameLayout root = (FrameLayout) super.createView(context);
        simpleActionBar.setBackButtonDrawable(null);
        compose = new FragmentFloatingButton(context, getResourceProvider());
        compose.setImageResource(R.drawable.floating_pencil);
        compose.setContentDescription(context.getString(R.string.YGramComposeSaved));
        compose.setOnClickListener(v -> {
            long owner = getUserConfig().getClientUserId();
            if (isPaused() || owner == 0 || owner != getArguments().getLong("dialog_id")
                    || currentAccount != UserConfig.selectedAccount || sharedMediaLayout.isActionModeShown()) return;
            Bundle args = new Bundle();
            args.putLong("user_id", owner);
            presentFragment(new ChatActivity(args));
        });
        root.addView(compose, FragmentFloatingButton.createDefaultLayoutParams());
        return root;
    }

    @Override protected void onViewCreated(View view) {
        super.onViewCreated(view);
        // Pager children receive dispatched insets without the standalone fragment container.
        ViewCompat.setOnApplyWindowInsetsListener(view, this::onInsetsInternal);
        ViewCompat.requestApplyInsets(view);
        onInsets(0, mSystemInsets.top, 0, mSystemInsets.bottom);
    }

    @Override public void onThemeColorsChanged() {
        super.onThemeColorsChanged();
        refreshHeader();
    }

    @Override public void onResume() {
        super.onResume();
        refreshHeader();
    }

    private void refreshHeader() {
        if (simpleActionBar == null) return;
        simpleActionBar.updateColors();
        if (!simpleActionBar.isSearchFieldVisible() && sharedMediaLayout != null && !sharedMediaLayout.isActionModeShown()) {
            simpleActionBar.setTitle(org.telegram.messenger.LocaleController.getString(R.string.SavedMessages));
        }
        simpleActionBar.invalidate();
    }

    @Override public void onInsets(int left, int top, int right, int bottom) {
        super.onInsets(left, top, right, bottom);
        if (compose != null) compose.setTranslationY(-bottom - AndroidUtilities.dp(
                DialogsActivity.MAIN_TABS_HEIGHT + DialogsActivity.MAIN_TABS_MARGIN));
    }

    @Override public boolean drawEdgeNavigationBar() { return false; }
    @Override public GlassSourceRenderNode getGlassSource() { return getBaseSimpleGlass().getGlassSource(); }
    @Override public GlassSourceRenderNode getFrostedGlassSource() { return getBaseSimpleGlass().getFrostedGlassSource(); }

    @Override public void onPause() {
        closeOpenMenuOverlay(true);
        super.onPause();
    }

    @Override public boolean canParentTabsSlide(MotionEvent event, boolean forward) {
        return sharedMediaLayout != null && !closeOpenMenuOverlay(false) && !simpleActionBar.isSearchFieldVisible()
                && sharedMediaLayout.canSlideToMainTab(event, forward);
    }

    @Override public void onParentScrollToTop() {
        if (sharedMediaLayout == null) return;
        RecyclerListView list = sharedMediaLayout.getCurrentListView();
        if (list != null) list.smoothScrollToPosition(0);
    }

    @Override public void onFragmentDestroy() {
        if (sharedMediaLayout != null) sharedMediaLayout.onDestroy();
        if (sharedMediaPreloader != null) {
            sharedMediaPreloader.removeDelegate(this);
            sharedMediaPreloader.onDestroy(this);
        }
        super.onFragmentDestroy();
    }
}

package org.telegram.ui.ygram;

import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;
import androidx.core.view.ViewCompat;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import android.view.MotionEvent;
import java.util.ArrayList;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.ygram.CategoryNavigation;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;
import org.telegram.ui.Components.ViewPagerFixed;
import org.telegram.ui.Components.blur3.utils.Blur3Utils;
import org.telegram.ui.Components.ScrollSlidingTextTabStrip;
import org.telegram.ui.Components.SharedMediaLayout;
import org.telegram.ui.Components.UniversalFragment;
import org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl;
import org.telegram.ui.DialogsActivity;
import org.telegram.ui.MainTabsActivity;
import org.telegram.utils.glass.BaseFragmentSimpleGlass;
import org.telegram.utils.glass.source.GlassSourceRenderNode;

/** Share Telegram's View as Chats tab strip and page geometry without reading the Saved account's content. */
public abstract class MediaListFragment extends UniversalFragment implements MainTabsActivity.TabFragmentDelegate {
    private ScrollSlidingTextTabStrip tabs;
    protected abstract boolean embedded();
    protected abstract String[] tabLabels();
    protected abstract void selectPage(int id);
    protected int selectedPage() { return 0; }
    protected String label(int id) { return ApplicationLoader.applicationContext.getString(id); }
    @Override protected boolean useSimpleActionBar() { return true; }
    @Override public boolean isSupportEdgeToEdge() { return true; }
    @Override public boolean drawEdgeNavigationBar() { return !embedded(); }
    @Override public GlassSourceRenderNode getGlassSource() { return getBaseSimpleGlass().getGlassSource(); }
    @Override public GlassSourceRenderNode getFrostedGlassSource() { return getBaseSimpleGlass().getFrostedGlassSource(); }
    @Override public void onParentScrollToTop() { if (listView != null) listView.smoothScrollToPosition(0); }

    protected UItem loadingItem() {
        return UItem.asCustom(new org.telegram.ui.Cells.LoadingCell(getContext(),
                AndroidUtilities.dp(32), AndroidUtilities.dp(92)));
    }

    @Override public void onThemeColorsChanged() {
        super.onThemeColorsChanged();
        if (simpleActionBar != null) simpleActionBar.updateColors();
        if (tabs != null) tabs.updateColors();
    }

    private CategoryPager pager;
    private View topFade, bottomFade;
    private int previewPage = -1;

    protected abstract void fillPreview(ArrayList<UItem> items, int page);

    protected final ActionBarMenuItem createOverflow(int id) {
        ActionBarMenuItem menu = simpleActionBar.createMenu().addItem(id, R.drawable.ic_ab_other);
        menu.setContentDescription(org.telegram.messenger.LocaleController.getString(R.string.AccDescrMoreOptions));
        menu.setSubMenuDelegate(new ActionBarMenuItem.ActionBarSubMenuItemDelegate() {
            @Override public void onShowSubMenu() {
                menu.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK);
            }
            @Override public void onHideSubMenu() {}
        });
        return menu;
    }

    @Override public void onPause() {
        closeOpenMenuOverlay(true);
        super.onPause();
    }

    @Override public boolean canParentTabsSlide(MotionEvent event, boolean forward) {
        if (pager == null || tabs == null || closeOpenMenuOverlay(false)) return false;
        return CategoryNavigation.allowParent(tabs.showTags(), forward, selectedPage() == 0,
                selectedPage() == tabs.getTabsCount() - 1, event != null && event.getY() < tabs.getY() + tabs.getHeight(),
                simpleActionBar.isSearchFieldVisible() || pager.busy() || tabs.isAnimatingIndicator());
    }

    @Override public boolean isSwipeBackEnabled(MotionEvent event) {
        return pager != null && !pager.busy() && !simpleActionBar.isSearchFieldVisible()
                && (tabs.showTags() || selectedPage() == 0) && super.isSwipeBackEnabled(event);
    }

    @Override public View createView(Context context) {
        setHasOwnBackground(true);
        FrameLayout root = (FrameLayout) super.createView(context);
        if (embedded()) simpleActionBar.setBackButtonDrawable(null);
        root.removeView(listView);
        tabs = new ScrollSlidingTextTabStrip(context, getResourceProvider());
        tabs.setInitialTabId(selectedPage());
        SharedMediaLayout.styleMediaTabs(tabs);
        String[] names = tabLabels();
        pager = new CategoryPager(context);
        root.addView(pager, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        pager.currentPosition = selectedPage();
        pager.setAdapter(new ViewPagerFixed.Adapter() {
            private boolean initial = true;
            @Override public int getItemCount() { return names.length; }
            @Override public View createView(int type) {
                UniversalRecyclerView list;
                if (initial) {
                    initial = false;
                    list = listView;
                } else {
                    list = new UniversalRecyclerView(MediaListFragment.this, MediaListFragment.this::fillItems,
                            MediaListFragment.this::onClick, MediaListFragment.this::onLongClick);
                }
                list.setSections(false);
                list.setSectionsDrawBackground(true);
                list.setClipToPadding(false);
                list.setCaptureSectionsDecoratorAllowed(true);
                glassEngine.addScrolledView(list);
                return list;
            }

            @Override public void bindView(View view, int position, int type) {
                UniversalRecyclerView list = (UniversalRecyclerView) view;
                if (list == listView) return;
                list.stopScroll();
                list.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
                previewPage = position;
                updateInsets(list);
                list.adapter.update(false);
                list.scrollToPosition(0);
            }
        });

        BaseFragmentSimpleGlass glass = getBaseSimpleGlass();
        // MediaActivity shades the category row together with the title. Keep both
        // overlays outside the list capture to prevent recursive glass rendering.
        topFade = new View(context);
        topFade.setBackground(glass.createActionBarFadeDrawable(topFade));
        root.addView(topFade, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 0, android.view.Gravity.TOP));
        glass.setViews(root, pager, simpleActionBar, getResourceProvider());
        glass.setCapture((canvas, position) -> {
            for (View page : pager.getViewPages()) {
                if (page instanceof UniversalRecyclerView && page.getVisibility() == View.VISIBLE) {
                    UniversalRecyclerView list = (UniversalRecyclerView) page;
                    Blur3Utils.captureRelativeParent(list, canvas, position, list, root);
                }
            }
        });
        simpleActionBar.setBackground(null);
        bottomFade = null;
        if (!embedded()) {
            bottomFade = new View(context);
            bottomFade.setBackground(glass.createNavigationBarFadeDrawable(bottomFade));
            root.addView(bottomFade, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 0, android.view.Gravity.BOTTOM));
        }
        tabs.setDelegate(new ScrollSlidingTextTabStrip.ScrollSlidingTabStripDelegate() {
            @Override public void onPageSelected(int id, boolean forward) {
                if (tabs.showTags() || !SharedConfig.animationsEnabled()) {
                    pager.currentPosition = id;
                    selectPage(id);
                    listView.scrollToPosition(0);
                } else {
                    pager.scrollToPosition(id);
                }
            }
            @Override public void onPageScrolled(float progress) {}
        });
        SharedMediaLayout.attachMediaTabs(root, tabs, glass.factory,
                BlurredBackgroundProviderImpl.simpleActionBar(getResourceProvider()));
        for (int i = 0; i < names.length; i++) tabs.addTextTab(i, names[i]);
        tabs.finishAddingTabs();
        tabs.setOpen(true);
        return root;
    }

    @Override protected final void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        if (listView != null && adapter != listView.adapter) {
            if (previewPage >= 0) fillPreview(items, previewPage);
        } else {
            fillCurrent(items);
        }
    }

    protected abstract void fillCurrent(ArrayList<UItem> items);

    /** Keep two reusable lists. A drag cannot issue network requests or change click targets. */
    protected void observePull(MotionEvent event) {}

    private final class CategoryPager extends ViewPagerFixed {
        private int indicatorTarget = -1;

        CategoryPager(Context context) {
            super(context, MediaListFragment.this.getResourceProvider());
            // RecyclerListView releases interception on DOWN and MOVE. Like NewsActivity,
            // keep the pending horizontal drag until the axis is known.
            setAllowDisallowInterceptTouch(false);
        }

        boolean busy() { return isTouch() || isManualScrolling() || viewPages[1] != null && viewPages[0].getTranslationX() != 0; }

        @Override public boolean canScrollHorizontally(int direction) {
            // MainTabsActivity asks the fragment about the actual direction and boundary.
            return false;
        }

        @Override protected boolean canScroll(MotionEvent event) {
            return !tabs.showTags() && !tabs.isAnimatingIndicator() && !simpleActionBar.isSearchFieldVisible()
                    && !closeOpenMenuOverlay(false)
                    && event != null && event.getY() >= tabs.getY() + tabs.getHeight();
        }

        private boolean ignorePreviewTouch;

        @Override public boolean dispatchTouchEvent(MotionEvent event) {
            // Preview rows use temporary indexes until the destination becomes current.
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) ignorePreviewTouch = busy();
            if (!ignorePreviewTouch) observePull(event);
            return ignorePreviewTouch || super.dispatchTouchEvent(event);
        }

        @Override public boolean onInterceptTouchEvent(MotionEvent event) {
            return !tabs.showTags() && super.onInterceptTouchEvent(event);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            return !tabs.showTags() && super.onTouchEvent(event);
        }

        @Override public void onStartTracking() {
            listView.stopScroll();
        }

        @Override public void onTabAnimationUpdate(boolean manual) {
            if (manual || viewPages[1] == null || isManualScrolling() || tabs.isAnimatingIndicator()) return;
            if (!isTouch() && currentProgress == 1f && viewPages[0].getTranslationX() == 0) {
                if (indicatorTarget >= 0) tabs.selectTabWithId(indicatorTarget, 0f);
                indicatorTarget = -1;
                tabs.setEnabled(true);
                return;
            }
            if (indicatorTarget >= 0 && indicatorTarget != nextPosition) tabs.selectTabWithId(indicatorTarget, 0f);
            if (isTouch() && tabs.isEnabled()) tabs.setEnabled(false);
            indicatorTarget = nextPosition;
            float width = Math.max(1, getWidth());
            tabs.selectTabWithId(nextPosition, Math.min(.9999f, Math.abs(viewPages[0].getTranslationX()) / width));
        }

        @Override protected void onItemSelected(View current, View old, int position, int previous) {
            if (pager != this) return;
            listView = (UniversalRecyclerView) current;
            listView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
            previewPage = -1;
            if (!tabs.isAnimatingIndicator()) tabs.selectTabWithId(position, 1f);
            indicatorTarget = -1;
            selectPage(position);
            listView.scrollToPosition(0);
        }

        @Override protected void onScrollEnd() {
            if (pager != this) return;
            if (indicatorTarget >= 0) tabs.selectTabWithId(indicatorTarget, 0f);
            indicatorTarget = previewPage = -1;
            if (!tabs.isAnimatingIndicator()) tabs.setEnabled(true);
        }

        @Override protected long getManualScrollDuration() { return tabs.animationDuration; }
    }

    @Override protected void onViewCreated(View view) {
        super.onViewCreated(view);
        if (embedded()) ViewCompat.setOnApplyWindowInsetsListener(view, this::onInsetsInternal);
        applyListInsets();
        ViewCompat.requestApplyInsets(view);
    }

    @Override public void onInsets(int left, int top, int right, int bottom) { applyListInsets(); }

    private void applyListInsets() {
        if (tabs == null || pager == null) return;
        for (View view : pager.getViewPages()) {
            if (view instanceof UniversalRecyclerView) updateInsets((UniversalRecyclerView) view);
        }
        if (bottomFade != null && bottomFade.getLayoutParams().height != mSystemInsets.bottom) {
            bottomFade.getLayoutParams().height = mSystemInsets.bottom;
            bottomFade.requestLayout();
        }
    }

    private void updateInsets(UniversalRecyclerView list) {
        int top = simpleActionBar.getOccupyStatusBar() ? Math.max(mSystemInsets.top, AndroidUtilities.statusBarHeight) : mSystemInsets.top;
        int y = SharedMediaLayout.getPagesTabsTop(top + ActionBar.getCurrentActionBarHeight());
        tabs.setTranslationY(y);
        int height = top + ActionBar.getCurrentActionBarHeight() + AndroidUtilities.dp(44);
        if (topFade != null && topFade.getLayoutParams().height != height) {
            topFade.getLayoutParams().height = height;
            topFade.requestLayout();
        }
        BaseFragmentSimpleGlass.setListViewParams(list, top, mSystemInsets.bottom, y - top + AndroidUtilities.dp(54),
                embedded() ? AndroidUtilities.dp(DialogsActivity.MAIN_TABS_HEIGHT_WITH_MARGINS) : 0);
    }
}

package org.telegram.ui.ygram;

import static org.telegram.messenger.LocaleController.getString;
import static org.telegram.ui.ChatActivity.*;

import android.content.Context;
import android.text.TextUtils;

import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import android.view.View;
import org.telegram.messenger.ygram.MenuOrder;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;

public final class MessageMenuOrder extends UniversalFragment {
    private static final String KEY = "ygram_message_menu_order";
    private static final String HIDDEN = KEY + "_hidden";
    private static final int RESET = -1;
    private static final LinkedHashMap<Integer, Integer> labels = new LinkedHashMap<>();
    private static final HashMap<Integer, Integer> variants = new HashMap<>();

    static {
        labels.put(OPTION_REPLY, R.string.Reply);
        labels.put(OPTION_COPY, R.string.Copy);
        labels.put(YGRAM_COPY_PHOTO, R.string.YGramCopyPhoto);
        labels.put(YGRAM_SELECT_TEXT, R.string.YGramSelectText);
        labels.put(OPTION_VIEW_REPLIES_OR_THREAD, R.string.ViewThread);
        labels.put(OPTION_COPY_LINK, R.string.CopyLink);
        labels.put(OPTION_VIEW_IN_TOPIC, R.string.ViewInTopic);
        labels.put(OPTION_SAVE_TO_GALLERY, R.string.SaveToGallery);
        labels.put(OPTION_SAVE_TO_DOWNLOADS_OR_MUSIC, R.string.SaveToDownloads);
        labels.put(OPTION_SHARE, R.string.ShareFile);
        labels.put(OPTION_ADD_TO_GIFS, R.string.SaveToGIFs);
        labels.put(OPTION_ADD_TO_STICKERS_OR_MASKS, R.string.AddToStickers);
        labels.put(OPTION_ADD_STICKER_TO_FAVORITES, R.string.AddToFavorites);
        labels.put(OPTION_ADD_CONTACT, R.string.AddContactTitle);
        labels.put(OPTION_COPY_PHONE_NUMBER, R.string.CopyNumber);
        labels.put(OPTION_CALL, R.string.Call);
        labels.put(OPTION_FORWARD, R.string.Forward);
        labels.put(YGRAM_SAVE, R.string.YGramSaveMessage);
        labels.put(YGRAM_STAR, R.string.YGramStar);
        labels.put(OPTION_PIN, R.string.PinMessage);
        labels.put(OPTION_TRANSLATE, R.string.TranslateMessage);
        labels.put(OPTION_EDIT, R.string.Edit);
        labels.put(OPTION_REPORT_CHAT, R.string.ReportChat);
        labels.put(OPTION_DELETE, R.string.Delete);
        labels.put(YGRAM_TIMER, R.string.YGramDeleteTimer);
        labels.put(YGRAM_ADD_STICKER, R.string.AddToStickerPack);

        variants.put(OPTION_UNPIN, OPTION_PIN);
        variants.put(OPTION_SAVE_TO_GALLERY2, OPTION_SAVE_TO_GALLERY);
        variants.put(OPTION_DELETE_STICKER_FROM_FAVORITES, OPTION_ADD_STICKER_TO_FAVORITES);
    }

    private static List<Integer> order(String saved) {
        return MenuOrder.read(saved, new ArrayList<>(labels.keySet()));
    }

    private static String savedOrder() {
        return MessagesController.getGlobalMainSettings().getString(KEY, "");
    }

    public static void apply(List<Integer> ids, List<CharSequence> items, List<Integer> icons) {
        java.util.Set<String> hidden = MessagesController.getGlobalMainSettings().getStringSet(HIDDEN, java.util.Collections.emptySet());
        if (!hidden.isEmpty() && ids.size() == items.size() && ids.size() == icons.size()) {
            for (int i = ids.size() - 1; i >= 0 && ids.size() > 1; --i) {
                int id = ids.get(i);
                Integer canonical = variants.get(id);
                if (canonical != null) id = canonical;
                if (labels.containsKey(id) && hidden.contains(String.valueOf(id))) {
                    ids.remove(i);
                    items.remove(i);
                    icons.remove(i);
                }
            }
        }
        String saved = savedOrder();
        // Unconfigured and reset menus keep Telegram's exact context-dependent order.
        if (!TextUtils.isEmpty(saved)) MenuOrder.apply(order(saved), variants, ids, items, icons);
    }

    @Override protected boolean useSimpleActionBar() { return true; }
    @Override public boolean isSupportEdgeToEdge() { return true; }
    @Override protected RecyclerListView getListViewForSimpleGlass() { return listView; }
    @Override protected CharSequence getTitle() {
        return org.telegram.messenger.ApplicationLoader.applicationContext.getString(R.string.YGramMessageMenuOrder);
    }

    @Override public View createView(Context context) {
        setHasOwnBackground(true);
        fragmentView = super.createView(context);
        listView.setSections();
        listView.setSectionsDrawBackground(true);
        listView.listenReorder((section, rows) -> {
            ArrayList<Integer> ids = new ArrayList<>();
            for (UItem row : rows) ids.add(row.id);
            MessagesController.getGlobalMainSettings().edit().putString(KEY, TextUtils.join(",", ids)).apply();
        });
        listView.allowReorder(true);
        return fragmentView;
    }

    @Override protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        Context context = org.telegram.messenger.ApplicationLoader.applicationContext;
        items.add(UItem.asButton(RESET, R.drawable.msg_reset, getString(R.string.Reset)));
        items.add(UItem.asShadow(context.getString(R.string.YGramMessageMenuOrderInfo)));
        adapter.reorderSectionStart();
        for (int id : order(savedOrder())) {
            if (id == YGRAM_STAR && !org.telegram.messenger.ygram.YGramOption.STARRED.enabled()) continue;
            if (id == YGRAM_TIMER && !org.telegram.messenger.ygram.YGramOption.TIMED_PHOTOS.enabled()) continue;
            int label = labels.get(id);
            String title = id == YGRAM_COPY_PHOTO || id == YGRAM_SELECT_TEXT || id == YGRAM_SAVE
                    || id == YGRAM_STAR || id == YGRAM_TIMER ? context.getString(label) : getString(label);
            boolean hidden = MessagesController.getGlobalMainSettings().getStringSet(HIDDEN, java.util.Collections.emptySet()).contains(String.valueOf(id));
            items.add(UItem.asButton(id, hidden ? R.drawable.msg_disable : R.drawable.list_reorder, title));
        }
        adapter.reorderSectionEnd();
    }

    @Override protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }

    @Override protected void onClick(UItem item, View view, int position, float x, float y) {
        Context context = view.getContext();
        if (listView.isReordering()) return;
        if (item.id == RESET) {
            MessagesController.getGlobalMainSettings().edit().remove(KEY).remove(HIDDEN).apply();
            listView.adapter.update(false);
            return;
        }
        if (!listView.adapter.isReorderItem(position)) return;
        boolean up = listView.adapter.isReorderItem(position - 1);
        boolean down = listView.adapter.isReorderItem(position + 1);
        ArrayList<String> choices = new ArrayList<>();
        java.util.Set<String> hidden = new java.util.HashSet<>(MessagesController.getGlobalMainSettings().getStringSet(HIDDEN, java.util.Collections.emptySet()));
        String key = String.valueOf(item.id);
        choices.add(context.getString(hidden.contains(key) ? R.string.YGramShowAction : R.string.YGramHideAction));
        if (up) choices.add(context.getString(R.string.YGramMenuMoveUp));
        if (down) choices.add(context.getString(R.string.YGramMenuMoveDown));
        listView.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK);
        showDialog(new AlertDialog.Builder(context, getResourceProvider()).setBlurredBackground(false).setDimAlpha(0.18f).setTitle(item.text)
                .setItems(choices.toArray(new String[0]), (dialog, which) -> {
                    if (which == 0) {
                        if (!hidden.remove(key)) hidden.add(key);
                        MessagesController.getGlobalMainSettings().edit().putStringSet(HIDDEN, hidden).apply();
                        listView.adapter.update(false);
                        return;
                    }
                    int target = position + (up && which == 1 ? -1 : 1);
                    listView.adapter.swapElements(position, target);
                    listView.adapter.reorderDone();
                    // A one-row move normally stays visible. Avoid scrolling the whole list.
                    if (target < listView.layoutManager.findFirstCompletelyVisibleItemPosition()
                            || target > listView.layoutManager.findLastCompletelyVisibleItemPosition()) {
                        listView.scrollToPosition(target);
                    }
                }).create());
    }
}

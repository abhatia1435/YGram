package org.telegram.ui.ygram;

import android.content.Context;
import android.os.Bundle;
import android.view.View;
import java.util.ArrayList;
import java.util.HashSet;
import org.telegram.SQLite.SQLiteCursor;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.ActionBarMenuSubItem;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;

/** A read-only, account-local window on the existing message cache. */
public class ActivityFeed extends MediaListFragment implements NotificationCenter.NotificationCenterDelegate {
    private static final int MENTION = 1, REPLY = 2, REACTION = 3, RETRY = -51;
    private static final int[] EVENTS = {NotificationCenter.didReceiveNewMessages, NotificationCenter.messagesRead,
            NotificationCenter.dialogsUnreadCounterChanged, NotificationCenter.dialogsUnreadReactionsCounterChanged,
            NotificationCenter.messagesReadContent, NotificationCenter.didUpdateReactions,
            NotificationCenter.messagesDeleted, NotificationCenter.replaceMessagesObjects, NotificationCenter.chatInfoDidLoad};
    private static final class Entry {
        final TLRPC.Message message;
        final long actor;
        final int date, type;
        boolean unread;
        final String emoji;
        MessageObject preview;
        Entry(TLRPC.Message message, long actor, int date, int type, boolean unread, String emoji) {
            this.message = message;
            this.actor = actor;
            this.date = date;
            this.type = type;
            this.unread = unread;
            this.emoji = emoji;
        }
    }

    private String eventKey(Entry e) {
        return e.message.dialog_id + ":" + e.message.id + ":" + e.type + ":" + e.actor + ":" + e.date + ":" + e.emoji;
    }

    private String readKey() {
        return "activity_read_" + owner;
    }

    // Local acknowledgement only. Never send read receipts for chats the user hasn't opened.
    private void readAll() {
        if (!active || currentAccount != UserConfig.selectedAccount || owner != getUserConfig().getClientUserId()) return;
        android.content.SharedPreferences prefs = getUserConfig().getToolPreferences();
        java.util.Set<String> acknowledged = new HashSet<>();
        for (Entry e : events) {
            if (e.unread) acknowledged.add(eventKey(e));
            e.unread = false;
        }
        for (String key : prefs.getStringSet(readKey(), java.util.Collections.emptySet())) {
            if (acknowledged.size() >= 4096) break;
            acknowledged.add(key);
        }
        prefs.edit().putStringSet(readKey(), acknowledged).apply();
        listView.adapter.update(true);
    }

    private void reconcile(Entry e, java.util.Set<String> acknowledged) {
        long dialog = e.message.dialog_id;
        TLRPC.Dialog d = getMessagesController().getDialog(dialog);
        if (e.type == REACTION) {
            if (d != null && d.unread_reactions_count == 0) e.unread = false;
        } else {
            Integer max = getMessagesController().dialogs_read_inbox_max.get(dialog);
            if ((max != null && max >= e.message.id) || (d != null && d.read_inbox_max_id >= e.message.id)) e.unread = false;
        }
        if (e.unread && acknowledged.contains(eventKey(e))) e.unread = false;
    }

    private final boolean tab;
    private final ArrayList<Entry> events = new ArrayList<>(), visible = new ArrayList<>();
    private int page, limit = 32, shown = 150;
    private volatile int generation;
    private boolean unread = true;
    private boolean active, more, loading, failed, refreshQueued;
    private ActionBarMenuSubItem expandAction;
    private boolean hasSnapshot, pendingMore, expandQueued;
    private long owner, onlyChat;
    private final Runnable refresh = this::read;

    public ActivityFeed(boolean tab) { this.tab = tab; }
    @Override protected boolean embedded() { return tab; }
    @Override protected CharSequence getTitle() { return label(R.string.YGramActivity); }
    @Override protected String[] tabLabels() {
        return new String[]{label(R.string.YGramFeedAll), label(R.string.YGramFeedMentions),
                label(R.string.YGramFeedReplies), label(R.string.YGramFeedReactions)};
    }
    @Override protected int selectedPage() { return page; }
    @Override protected void selectPage(int id) { page = id; listView.adapter.update(false); }

    @Override public View createView(Context context) {
        emptyAnimations.clear();
        View root = super.createView(context);
        ActionBarMenuItem menu = createOverflow(-52);
        ActionBarMenuSubItem filter = menu.addSubItem(1, R.drawable.msg_markunread, label(R.string.YGramFeedUnread));
        updateUnreadAction(filter);
        filter.setOnClickListener(v -> {
            menu.closeSubMenu();
            if (!active) return;
            unread = !unread;
            updateUnreadAction(filter);
            selectPage(page);
            listView.scrollToPosition(0);
        });
        menu.addSubItem(4, R.drawable.msg_markread, label(R.string.YGramReadActivity)).setOnClickListener(v -> {
            menu.closeSubMenu();
            readAll();
        });
        expandAction = menu.addSubItem(3, R.drawable.msg_discussion, label(R.string.YGramFeedMore));
        expandAction.setVisibility(more ? View.VISIBLE : View.GONE);
        expandAction.setOnClickListener(v -> {
            menu.closeSubMenu();
            if (!active || !more) return;
            if (loading) expandQueued = true;
            else { showScanCount = true; limit += 32; shown += 150; read(); }
        });
        return root;
    }

    private final android.util.SparseArray<org.telegram.ui.Components.RLottieImageView> emptyAnimations = new android.util.SparseArray<>();

    private void arm(boolean value) {
        if (armed == value) return;
        armed = value;
        if (simpleActionBar != null) simpleActionBar.setTitle(value ? label(R.string.YGramReleaseRefresh) : getTitle());
        if (value) TabFeedback.tick(listView, true);
    }

    private float pullX, pullY;
    private boolean trackingPull, armed, showScanCount;
    private int scanned;

    @Override protected void observePull(android.view.MotionEvent e) {
        int action = e.getActionMasked();
        if (action == android.view.MotionEvent.ACTION_DOWN) {
            trackingPull = active && !loading && !listView.canScrollVertically(-1);
            pullX = e.getX();
            pullY = e.getY();
            arm(false);
        } else if (trackingPull) {
            float dy = e.getY() - pullY;
            if (action == android.view.MotionEvent.ACTION_CANCEL || e.getPointerCount() != 1 ||
                    Math.abs(e.getX() - pullX) > AndroidUtilities.dp(24) || dy < -AndroidUtilities.dp(6)) {
                trackingPull = false;
            } else if (action == android.view.MotionEvent.ACTION_MOVE) {
                boolean ready = dy >= AndroidUtilities.dp(76);
                arm(ready);
            } else if (action == android.view.MotionEvent.ACTION_UP) {
                trackingPull = false;
                if (armed && active && !loading && !listView.canScrollVertically(-1)) {
                    showScanCount = true;
                    read();
                }
            }
        }
        if (!trackingPull) arm(false);
    }

    private void updateUnreadAction(ActionBarMenuSubItem action) {
        action.setTextAndIcon(label(unread ? R.string.YGramFeedShowAll : R.string.YGramFeedUnread),
                unread ? R.drawable.msg_discussion : R.drawable.msg_markunread);
    }

    @Override public boolean onFragmentCreate() {
        if (!super.onFragmentCreate()) return false;
        owner = getUserConfig().getClientUserId();
        return owner != 0;
    }

    @Override public void onResume() {
        super.onResume();
        if (active) return;
        active = true;
        for (int i = 0; i < emptyAnimations.size(); i++) playEmpty(emptyAnimations.valueAt(i));
        for (int event : EVENTS) getNotificationCenter().addObserver(this, event);
        read();
    }

    private void stop() {
        if (!active) return;
        active = loading = refreshQueued = expandQueued = false;
        for (int i = 0; i < emptyAnimations.size(); i++) emptyAnimations.valueAt(i).stopAnimation();
        trackingPull = showScanCount = false;
        arm(false);
        generation++;
        AndroidUtilities.cancelRunOnUIThread(refresh);
        for (int event : EVENTS) getNotificationCenter().removeObserver(this, event);
    }
    @Override public void onPause() { stop(); super.onPause(); }
    @Override public void onFragmentDestroy() { stop(); super.onFragmentDestroy(); }
    @Override public void didReceivedNotification(int id, int account, Object... args) {
        if (!active || account != currentAccount || refreshQueued) return;
        refreshQueued = true;
        if (!loading) AndroidUtilities.runOnUIThread(refresh, 120);
    }

    private boolean allowed(long id) {
        if (id == owner || !(DialogObject.isUserDialog(id) || DialogObject.isChatDialog(id))) return false;
        if (id < 0 && ChatObject.isNotInChat(getMessagesController().getChat(-id))) return false;
        return !getMessagesController().isPeerNoForwards(id);
    }

    private void read() {
        if (!active || listView == null || currentAccount != UserConfig.selectedAccount
                || owner != getUserConfig().getClientUserId()) return;
        if (loading) { refreshQueued = true; return; }
        AndroidUtilities.cancelRunOnUIThread(refresh);
        refreshQueued = pendingMore = false;
        loading = true;
        int token = ++generation;
        // Retain completed snapshots, including empty categories, while refreshing.
        boolean removed = events.removeIf(e -> !allowed(e.message.dialog_id));
        if (removed) listView.adapter.update(false);
        ArrayList<Long> ids = new ArrayList<>();
        HashSet<Long> seen = new HashSet<>();
        for (TLRPC.Dialog d : getMessagesController().getAllDialogs()) {
            if (!allowed(d.id) || !seen.add(d.id)) continue;
            if (ids.size() == limit) { pendingMore = true; break; }
            ids.add(d.id);
        }
        scanned = ids.size();
        scan(getMessagesStorage(), ids, new ArrayList<>(), 0, token);
    }

    // Yield the storage queue every four chats so normal chat loads never wait for the whole scan.
    private void scan(MessagesStorage storage, ArrayList<Long> ids, ArrayList<Entry> result, int start, int token) {
        storage.getStorageQueue().postRunnable(() -> {
            if (token != generation) return;
            int end = Math.min(ids.size(), start + 4);
            try {
                for (int i = start; i < end; i++) readChat(storage, ids.get(i), result);
                if (end < ids.size()) {
                    scan(storage, ids, result, end, token);
                    return;
                }
                result.sort((a, b) -> Integer.compare(b.date, a.date));
                AndroidUtilities.runOnUIThread(() -> publish(token, result));
            } catch (Exception ex) {
                AndroidUtilities.runOnUIThread(() -> publish(token, null));
            }
        });
    }

    private void publish(int token, ArrayList<Entry> result) {
        if (!active || token != generation || currentAccount != UserConfig.selectedAccount
                || owner != getUserConfig().getClientUserId()) return;
        loading = false;
        boolean changed = failed || !hasSnapshot || result == null || showScanCount;
        failed = result == null;
        if (!failed) {
            hasSnapshot = true;
            more = pendingMore;
            if (expandAction != null) expandAction.setVisibility(more ? View.VISIBLE : View.GONE);
            java.util.Set<String> acknowledged = getUserConfig().getToolPreferences()
                    .getStringSet(readKey(), java.util.Collections.emptySet());
            result.removeIf(e -> !allowed(e.message.dialog_id));
            changed |= result.size() != events.size();
            for (int i = 0; i < result.size(); i++) {
                Entry e = result.get(i);
                reconcile(e, acknowledged);
                if (!changed) {
                    Entry old = events.get(i);
                    changed = old.unread != e.unread || !eventKey(old).equals(eventKey(e))
                            || old.message.edit_date != e.message.edit_date
                            || !android.text.TextUtils.equals(old.message.message, e.message.message);
                }
            }
            if (changed) {
                events.clear();
                events.addAll(result);
            }
        } else {
            events.removeIf(e -> !allowed(e.message.dialog_id));
        }
        if (changed) listView.adapter.update(false);
        if (showScanCount && !failed && getContext() != null) {
            org.telegram.ui.Components.BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check,
                    getContext().getString(R.string.YGramFeedScanned, scanned)).show();
        }
        showScanCount = false;
        boolean expand = expandQueued;
        expandQueued = false;
        if (expand && more && !failed) {
            showScanCount = true;
            limit += 32;
            shown += 150;
            read();
        } else if (refreshQueued) AndroidUtilities.runOnUIThread(refresh, 160);
    }

    private void readChat(MessagesStorage storage, long dialog, ArrayList<Entry> result) throws Exception {
        SQLiteCursor rows = storage.getDatabase().queryFinalized(
                "SELECT m.mid,m.data,m.read_state,m.out,m.mention,m.date,m.thread_reply_id " +
                "FROM messages_v2 m WHERE m.uid=? AND m.mid>0 AND m.ttl=0 ORDER BY m.date DESC,m.mid DESC LIMIT 80", dialog);
        try {
            while (rows.next()) {
                boolean out = rows.intValue(3) != 0;
                boolean mention = rows.intValue(4) != 0;
                // thread_reply_id can point to the topic root. The actual parent is in the TL header.
                if (!out && !mention && rows.intValue(6) == 0) continue;
                NativeByteBuffer data = rows.byteBufferValue(1);
                if (data == null) continue;
                TLRPC.Message m;
                try { m = TLRPC.Message.TLdeserialize(data, data.readInt32(false), false); }
                finally { data.reuse(); }
                if (m == null || m.action != null) continue;
                m.id = rows.intValue(0);
                m.dialog_id = dialog;
                m.date = rows.intValue(5);
                MessageObject.setUnreadFlags(m, rows.intValue(2));
                if (!MessageTools.canKeep(m)) continue;
                if (!out) {
                    boolean reply = m.reply_to != null && m.reply_to.reply_to_msg_id > 0
                            && MessageObject.getReplyToDialogId(m) == dialog
                            && storage.getDatabase().executeInt(
                                    "SELECT 1 FROM messages_v2 WHERE uid=? AND mid=? AND out=1",
                                    dialog, m.reply_to.reply_to_msg_id) != null;
                    if (!mention && !reply) continue;
                    long sender = DialogObject.getPeerDialogId(m.from_id);
                    if (sender == 0) sender = dialog;
                    if (sender == owner) continue;
                    result.add(new Entry(m, sender, m.date, reply ? REPLY : MENTION,
                            m.unread, ""));
                } else if (m.reactions != null && !m.reactions.reactions_as_tags) {
                    Integer state = storage.getDatabase().executeInt(
                            "SELECT state FROM reaction_mentions WHERE dialog_id=? AND message_id=?", dialog, m.id);
                    for (TLRPC.MessagePeerReaction r : m.reactions.recent_reactions) {
                        long actor = DialogObject.getPeerDialogId(r.peer_id);
                        if (actor == owner || actor == 0) continue;
                        String emoji = r.reaction instanceof TLRPC.TL_reactionEmoji
                                ? ((TLRPC.TL_reactionEmoji) r.reaction).emoticon : "";
                        result.add(new Entry(m, actor, r.date > 0 ? r.date : m.date, REACTION, r.unread && (state == null || state != 0), emoji));
                    }
                }
            }
        } finally { rows.dispose(); }
    }

    private String name(long id) {
        String text = DialogObject.getDialogTitle(id < 0 ? getMessagesController().getChat(-id) : getMessagesController().getUser(id));
        return android.text.TextUtils.isEmpty(text) ? label(R.string.YGramFeedUnknown) : text;
    }

    @Override protected void fillCurrent(ArrayList<UItem> items) {
        visible.clear();
        fillPage(items, page, visible);
    }

    @Override protected void fillPreview(ArrayList<UItem> items, int id) {
        fillPage(items, id, new ArrayList<>());
    }

    private void playEmpty(org.telegram.ui.Components.RLottieImageView duck) {
        if (android.os.Build.VERSION.SDK_INT >= 26 && !android.animation.ValueAnimator.areAnimatorsEnabled()) {
            duck.setProgress(.5f);
        } else if (active) duck.playAnimation();
    }

    private UItem caughtUpItem(int slot) {
        org.telegram.ui.Components.RLottieImageView previous = emptyAnimations.get(slot);
        if (previous != null && previous.getParent() instanceof android.widget.LinearLayout) {
            return UItem.asCustom((View) previous.getParent(), 168);
        }
        android.widget.LinearLayout box = new android.widget.LinearLayout(getContext());
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        box.setGravity(android.view.Gravity.CENTER);
        org.telegram.ui.Components.RLottieImageView duck = new org.telegram.ui.Components.RLottieImageView(getContext());
        duck.setAutoRepeat(true);
        duck.setAnimation(R.raw.utyan_draw, 92, 92);
        box.addView(duck, AndroidUtilities.dp(92), AndroidUtilities.dp(92));
        emptyAnimations.put(slot, duck);
        playEmpty(duck);
        android.widget.TextView text = new android.widget.TextView(getContext());
        text.setText(label(R.string.YGramCaughtUp));
        text.setGravity(android.view.Gravity.CENTER);
        text.setTextSize(18);
        text.setTypeface(org.telegram.messenger.AndroidUtilities.bold());
        org.telegram.ui.ActionBar.ThemeBind.textColor(text,
                org.telegram.ui.ActionBar.Theme.key_emptyListPlaceholder, getResourceProvider());
        box.addView(text);
        return UItem.asCustom(box, 168);
    }

    private void fillPage(ArrayList<UItem> items, int page, ArrayList<Entry> visible) {
        if (onlyChat != 0) items.add(UItem.asButton(-53, name(onlyChat), label(R.string.YGramFeedAll)));
        for (Entry e : events) {
            if (page != 0 && e.type != page || unread && !e.unread || onlyChat != 0 && onlyChat != e.message.dialog_id) continue;
            if (visible.size() == shown) {
                items.add(UItem.asButton(-54, label(R.string.YGramFeedMoreEvents)));
                break;
            }
            if (e.preview == null) e.preview = new MessageObject(currentAccount, e.message, false, false);
            if (e.preview.isHiddenSensitive() || e.preview.hasMediaSpoilers() || e.preview.isPaidSuggestedPostProtected()) continue;
            visible.add(e);
            int res = e.type == REACTION ? R.string.YGramFeedReacted : e.type == REPLY ? R.string.YGramFeedReply : R.string.YGramFeedMention;
            android.text.SpannableStringBuilder line = new android.text.SpannableStringBuilder("\uFFFC  ");
            int icon = e.type == REACTION ? R.drawable.msg_reactions : e.type == REPLY ? R.drawable.msg_reply_small : R.drawable.msg_mention;
            org.telegram.ui.Components.ColoredImageSpan badge = new org.telegram.ui.Components.ColoredImageSpan(icon, org.telegram.ui.Components.ColoredImageSpan.ALIGN_CENTER);
            badge.setSize(AndroidUtilities.dp(16));
            line.setSpan(badge, 0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            line.append(String.format(label(res), name(e.actor), e.emoji));
            if (e.unread) line.append("  ●");
            items.add(UItem.asHeader(line));
            items.add(UItem.asSearchMessage(visible.size(), e.preview).onBind(view -> {
                if (view instanceof org.telegram.ui.Cells.DialogCell)
                    ((org.telegram.ui.Cells.DialogCell) view).setDialog(e.message.dialog_id, e.preview, e.date, false, false);
            }));
        }
        if (failed) items.add(UItem.asButton(RETRY, R.drawable.msg_retry, label(R.string.YGramFeedError)));
        else if (visible.isEmpty() && hasSnapshot) {
            if (unread && onlyChat == 0) items.add(caughtUpItem(page));
            else items.add(UItem.asShadow(label(R.string.YGramFeedEmpty)));
        }
        // Do not briefly show the footer at the top before the first storage result.
        if (!failed && !hasSnapshot) return;
        items.add(UItem.asShadow(label(R.string.YGramFeedInfo)));
    }

    @Override protected void onClick(UItem item, View view, int position, float x, float y) {
        if (item.id == -54) { shown += 150; selectPage(page); return; }
        if (item.id == RETRY) { read(); return; }
        if (item.id == -53) { onlyChat = 0; selectPage(page); return; }
        if (item.id <= 0 || item.id > visible.size()) return;
        TLRPC.Message message = visible.get(item.id - 1).message;
        if (!allowed(message.dialog_id)) return;
        Bundle args = new Bundle();
        args.putLong(message.dialog_id > 0 ? "user_id" : "chat_id", Math.abs(message.dialog_id));
        args.putInt("message_id", message.id);
        if (getMessagesController().checkCanOpenChat(args, this)) presentFragment(new ChatActivity(args));
    }

    @Override protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        if (item.id <= 0 || item.id > visible.size()) return false;
        onlyChat = onlyChat == 0 ? visible.get(item.id - 1).message.dialog_id : 0;
        selectPage(page);
        listView.scrollToPosition(0);
        return true;
    }
}

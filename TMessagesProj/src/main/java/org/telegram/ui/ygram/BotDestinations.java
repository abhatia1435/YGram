package org.telegram.ui.ygram;

import android.content.Context;
import android.text.TextUtils;
import android.view.View;
import android.widget.EditText;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Locale;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

/** Explicit review, then one Telegram operation at a time. Nothing is queued across screens. */
public final class BotDestinations extends UniversalFragment implements NotificationCenter.NotificationCenterDelegate {
    private final long botId;
    private final boolean removing;
    private boolean includeAdmins;
    private final StringBuilder removalSkips = new StringBuilder();
    private org.telegram.ui.Components.LineProgressView progress;
    private long owner;
    private ActionBarMenuItem reviewButton;
    private final LinkedHashSet<Long> selected = new LinkedHashSet<>();
    private final ArrayList<Long> rows = new ArrayList<>();
    private final ArrayList<Target> queue = new ArrayList<>();
    private BatchGuard guard;
    private boolean admin = true, full = false, running, active, stopping;
    private int updated, skipped, failed;
    private String query = "", result = "";

    private static final class Target {
        final long id;
        final String title;
        final TLRPC.TL_chatAdminRights rights;
        final String preview;
        Target(TLRPC.Chat chat, TLRPC.TL_chatAdminRights rights, String preview) {
            id = chat.id;
            title = chat.title;
            this.rights = rights;
            this.preview = preview;
        }
    }

    public BotDestinations(long botId) { this(botId, false); }
    public BotDestinations(long botId, boolean removing) {
        this.botId = botId;
        this.removing = removing;
        if (removing) admin = false;
    }
    private String text(int id, Object... args) { return ApplicationLoader.applicationContext.getString(id, args); }
    @Override protected boolean useSimpleActionBar() { return true; }
    @Override protected org.telegram.ui.Components.RecyclerListView getListViewForSimpleGlass() { return listView; }
    @Override protected CharSequence getTitle() { return LocaleController.getString(R.string.SelectChat); }

    @Override public boolean onFragmentCreate() {
        if (!super.onFragmentCreate()) return false;
        owner = getUserConfig().getClientUserId();
        return valid();
    }
    private boolean valid() {
        TLRPC.User bot = getMessagesController().getUser(botId);
        return owner != 0 && currentAccount == UserConfig.selectedAccount && owner == getUserConfig().getClientUserId()
                && !getMessagesController().isFrozen() && bot != null && bot.bot && !bot.deleted;
    }

    @Override public View createView(Context context) {
        View root = super.createView(context);
        ActionBarMenuItem search = simpleActionBar.createMenu().addItem(-20, R.drawable.outline_header_search).setIsSearchField(true);
        search.setSearchFieldHint(text(R.string.YGramBotSearch));
        search.setActionBarMenuItemSearchListener(new ActionBarMenuItem.ActionBarMenuItemSearchListener() {
            @Override public void onTextChanged(EditText input) { filter(input.getText().toString()); }
            @Override public void onSearchCollapse() { filter(""); }
        });
        reviewButton = simpleActionBar.createMenu().addItem(-21, R.drawable.ic_ab_done);
        reviewButton.setContentDescription(LocaleController.getString(R.string.Done));
        reviewButton.setOnClickListener(v -> review());
        updateReviewButton();
        return root;
    }
    private void filter(String value) {
        query = value.trim().toLowerCase(Locale.ROOT);
        update();
        listView.scrollToPosition(0);
    }
    @Override public void onResume() {
        super.onResume();
        active = true;
        getNotificationCenter().addObserver(this, NotificationCenter.dialogsNeedReload);
        update();
    }
    @Override public void onPause() {
        active = false;
        stopping = true;
        getNotificationCenter().removeObserver(this, NotificationCenter.dialogsNeedReload);
        super.onPause();
    }
    @Override public void onFragmentDestroy() {
        active = false;
        stopping = true;
        getNotificationCenter().removeObserver(this, NotificationCenter.dialogsNeedReload);
        super.onFragmentDestroy();
    }
    @Override public void didReceivedNotification(int id, int account, Object... args) {
        if (!running && currentAccount == account) update();
    }
    private void updateReviewButton() {
        if (reviewButton == null) return;
        reviewButton.setVisibility(!running && !selected.isEmpty() ? View.VISIBLE : View.GONE);
        reviewButton.setContentDescription(text(R.string.YGramBotReview, selected.size()));
        if (android.os.Build.VERSION.SDK_INT >= 26) reviewButton.setTooltipText(reviewButton.getContentDescription());
    }
    private void update() {
        if (!active || listView == null) return;
        updateReviewButton();
        listView.adapter.update(false);
    }

    private boolean eligible(TLRPC.Chat c) {
        if (c == null || ChatObject.isNotInChat(c) || c.migrated_to != null || ChatObject.isMonoForum(c)
                || ChatObject.isCommunity(c) || TextUtils.isEmpty(c.title)) return false;
        boolean broadcast = ChatObject.isChannelAndNotMegaGroup(c);
        TLRPC.User bot = getMessagesController().getUser(botId);
        if (bot == null || bot.bot_nochats && !broadcast) return false;
        if (removing) return c.creator || ChatObject.canBlockUsers(c);
        if (admin) return c.creator || ChatObject.isChannel(c) && ChatObject.canAddAdmins(c);
        return !broadcast && ChatObject.canAddUsers(c) && ChatObject.canAddBotsToChat(c);
    }

    @Override protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        rows.clear();
        if (running) {
            if (progress == null) {
                progress = new org.telegram.ui.Components.LineProgressView(getParentActivity());
                progress.setProgressColor(org.telegram.ui.ActionBar.Theme.getColor(org.telegram.ui.ActionBar.Theme.key_windowBackgroundWhiteBlueText));
            }
            progress.setProgress((updated + skipped + failed) / (float) Math.max(1, queue.size()), true);
            items.add(UItem.asCustom(progress, 4));
            items.add(UItem.asHeader(text(R.string.YGramBatchProgress,
                    updated + skipped + failed, queue.size())));
            if (!stopping) items.add(UItem.asButton(-5, text(R.string.YGramBotStop)));
            return;
        }
        if (!result.isEmpty()) items.add(UItem.asShadow(result));
        // Done remains in the header so toggling the first chat never shifts the entire list.
        if (removing) {
            items.add(UItem.asSwitch(-6, text(R.string.YGramRemoveAdmins)).setChecked(includeAdmins));
            items.add(UItem.asShadow(removalNotice()));
        } else {
            items.add(UItem.asSwitch(-2, text(R.string.YGramBotAdmin)).setChecked(admin));
            if (admin) items.add(UItem.asSwitch(-3, text(R.string.YGramBotGrant)).setChecked(full));
            items.add(UItem.asShadow(text(admin ? R.string.YGramBotGrantInfo : R.string.YGramBotAdminInfo)));
        }
        ArrayList<TLRPC.Chat> channels = new ArrayList<>(), myGroups = new ArrayList<>(), groups = new ArrayList<>();
        HashSet<Long> seen = new HashSet<>();
        MessagesController controller = getMessagesController();
        appendEligible(controller.dialogsMyChannels, channels, seen);
        appendEligible(controller.dialogsMyGroups, myGroups, seen);
        if (removing) {
            for (TLRPC.Dialog d : controller.getAllDialogs()) {
                if (!DialogObject.isChatDialog(d.id) || !seen.add(d.id)) continue;
                TLRPC.Chat c = controller.getChat(-d.id);
                if (eligible(c) && c.title.toLowerCase(Locale.ROOT).contains(query))
                    (ChatObject.isChannelAndNotMegaGroup(c) ? channels : groups).add(c);
            }
        } else appendEligible(controller.dialogsCanAddUsers, groups, seen);
        addSection(items, channels, R.string.MyChannels);
        addSection(items, myGroups, R.string.MyGroups);
        addSection(items, groups, R.string.FilterGroups);
        if (rows.isEmpty()) items.add(UItem.asShadow(text(R.string.YGramBotEmpty)));
        if (!getMessagesController().isServerDialogsEndReached(0) || !getMessagesController().isServerDialogsEndReached(1))
            items.add(UItem.asButton(-4, text(R.string.YGramBotMore)));
    }

    private void appendEligible(Iterable<TLRPC.Dialog> source, ArrayList<TLRPC.Chat> output, HashSet<Long> seen) {
        for (TLRPC.Dialog d : source) {
            if (!DialogObject.isChatDialog(d.id) || !seen.add(d.id)) continue;
            TLRPC.Chat c = getMessagesController().getChat(-d.id);
            if (eligible(c) && c.title.toLowerCase(Locale.ROOT).contains(query)) output.add(c);
        }
    }

    private void addSection(ArrayList<UItem> items, ArrayList<TLRPC.Chat> chats, int heading) {
        if (chats.isEmpty()) return;
        items.add(UItem.asGraySection(LocaleController.getString(heading)));
        for (TLRPC.Chat c : chats) {
            rows.add(c.id);
            UItem row = UItem.asProfileCell(c).setId(rows.size()).setChecked(selected.contains(c.id));
            if (c.participants_count == 0) {
                boolean channel = ChatObject.isChannelAndNotMegaGroup(c);
                row.subtext = LocaleController.getString(ChatObject.isPublic(c)
                        ? (channel ? R.string.ChannelPublic : R.string.MegaPublic)
                        : (channel ? R.string.ChannelPrivate : R.string.MegaPrivate));
            }
            items.add(row);
        }
    }

    @Override protected void onClick(UItem item, View view, int position, float x, float y) {
        if (running) {
            if (item.id == -5) { stopping = true; update(); }
            return;
        }
        if (item.id == -1) { review(); return; }
        if (item.id == -6 && removing) includeAdmins = !includeAdmins;
        else if (item.id == -2) { admin = !admin; full = false; selected.clear(); }
        else if (item.id == -3 && admin && !removing) full = !full;
        else if (item.id == -4) {
            for (int folder = 0; folder <= 1; folder++) {
                if (!getMessagesController().isServerDialogsEndReached(folder))
                    getMessagesController().loadDialogs(folder, -1, 100, false);
            }
            return;
        } else if (item.id > 0 && item.id <= rows.size()) {
            long chat = rows.get(item.id - 1);
            if (!selected.remove(chat)) selected.add(chat);
            if (view instanceof org.telegram.ui.Cells.ProfileSearchCell && result.isEmpty()) {
                item.checked = selected.contains(chat);
                ((org.telegram.ui.Cells.ProfileSearchCell) view).setChecked(item.checked, true);
                updateReviewButton();
                return;
            }
        } else return;
        result = "";
        update();
    }
    @Override protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        if (running || item.id <= 0 || item.id > rows.size()) return false;
        onClick(item, view, position, x, y);
        return true;
    }

    private boolean grant(ArrayList<String> names, boolean allowed, int label) {
        if (allowed) names.add(LocaleController.getString(label));
        return allowed;
    }
    private Target target(TLRPC.Chat c) {
        if (!eligible(c)) return null;
        if (!admin) return new Target(c, null, "");
        TLRPC.TL_chatAdminRights r = new TLRPC.TL_chatAdminRights();
        r.other = true;
        if (!ChatObject.isChannel(c)) {
            r.change_info = true;
            return new Target(c, r, text(R.string.YGramBotSingleRole));
        }
        if (!full) return new Target(c, r, text(R.string.YGramBotBasic));
        boolean channel = ChatObject.isChannelAndNotMegaGroup(c);
        boolean creator = c.creator;
        TLRPC.TL_chatAdminRights a = c.admin_rights;
        if (!creator && a == null) return null;
        ArrayList<String> names = new ArrayList<>();
        r.change_info = grant(names, creator || a.change_info, channel ? R.string.EditAdminChangeChannelInfo : R.string.EditAdminChangeGroupInfo);
        r.post_messages = grant(names, channel && (creator || a.post_messages), R.string.EditAdminPostMessages);
        r.edit_messages = grant(names, channel && (creator || a.edit_messages), R.string.EditAdminEditMessages);
        r.delete_messages = grant(names, creator || a.delete_messages, R.string.EditAdminDeleteMessages);
        r.invite_users = grant(names, creator || a.invite_users, R.string.EditAdminAddUsers);
        r.ban_users = grant(names, creator || a.ban_users, R.string.EditAdminBanUsers);
        r.pin_messages = grant(names, !channel && (creator || a.pin_messages), R.string.EditAdminPinMessages);
        r.manage_topics = grant(names, c.forum && (creator || a.manage_topics), R.string.ManageTopicsPermission);
        r.manage_call = grant(names, creator || a.manage_call, R.string.StartVoipChatPermission);
        // The native Add Bot screen omits member tags. Anonymous identity stays off.
        r.manage_direct_messages = grant(names, channel && (creator || a.manage_direct_messages), R.string.EditAdminManageDirect);
        r.manage_welcome_messages = grant(names, creator || a.manage_welcome_messages, R.string.EditAdminBotGroupSendWelcomeMessages);
        r.post_stories = grant(names, creator || a.post_stories, R.string.EditAdminPostStories);
        r.edit_stories = grant(names, creator || a.edit_stories, R.string.EditAdminEditStories);
        r.delete_stories = grant(names, creator || a.delete_stories, R.string.EditAdminDeleteStories);
        r.add_admins = grant(names, creator || a.add_admins, R.string.EditAdminAddAdmins);
        return new Target(c, r, TextUtils.join(", ", names));
    }

    private String removalNotice() {
        return text(R.string.YGramRemoveInfo) + " " + text(includeAdmins ? R.string.YGramRemoveAdminInfo : R.string.YGramKeepAdmins);
    }

    private void review() {
        if (!valid() || selected.isEmpty() || !active || running) return;
        TLRPC.User bot = getMessagesController().getUser(botId);
        ArrayList<Target> plan = new ArrayList<>();
        StringBuilder body = new StringBuilder();
        java.util.LinkedHashMap<String, ArrayList<String>> grouped = new java.util.LinkedHashMap<>();
        if (removing) body.append(removalNotice());
        else if (admin && full) body.append(text(R.string.YGramBotRights));
        for (long id : new ArrayList<>(selected)) {
            Target t = target(getMessagesController().getChat(id));
            if (t == null) {
                selected.remove(id);
                result = text(R.string.YGramBotUnavailable);
                update();
                return;
            }
            plan.add(t);
            grouped.computeIfAbsent(t.preview, key -> new ArrayList<>()).add(t.title);
        }
        for (String rights : grouped.keySet()) {
            if (body.length() > 0) body.append("\n\n");
            body.append(TextUtils.join(", ", grouped.get(rights)));
            if (admin && !rights.isEmpty()) body.append("\n").append(rights);
        }
        AlertDialog confirmation = new AlertDialog.Builder(getParentActivity(), getResourceProvider()).setBlurredBackground(false).setDimAlpha(.18f)
                .setTitle(text(removing ? R.string.YGramRemoveConfirm : admin ? R.string.YGramBotConfirm : R.string.YGramBotMemberConfirm, bot.username, plan.size()))
                .setMessage(body.toString())
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                .setPositiveButton(LocaleController.getString(removing ? R.string.Remove : R.string.Add), (d, which) -> {
                    if (!valid() || !active || running) return;
                    guard = new BatchGuard(currentAccount);
                    if (!guard.begin(plan.size())) return;
                    queue.clear();
                    queue.addAll(plan);
                    stopping = false;
                    running = true;
                    updated = skipped = failed = 0;
                    removalSkips.setLength(0);
                    listView.scrollToPosition(0);
                    next();
                }).create();
        showDialog(confirmation);
        if (removing || (admin && full)) confirmation.redPositive();
    }

    private String summary() {
        return text(R.string.YGramBotResult, updated, skipped, failed, queue.size() - updated - skipped - failed);
    }
    private void finishBatch() {
        if (guard != null) guard.end();
        running = false;
        progress = null;
        result = summary() + removalSkips.toString() + (failed == 0 ? "" : "\n" + text(R.string.YGramBotReason));
        update();
    }
    private boolean ready(Target t) {
        if (!running || !active || stopping || !valid() || !guard.ready()) return false;
        Target now = target(getMessagesController().getChat(t.id));
        return now != null && now.title.equals(t.title) && now.preview.equals(t.preview);
    }
    private void next() {
        int index = updated + skipped;
        if (stopping || !active || index >= queue.size()) { finishBatch(); return; }
        Target t = queue.get(index);
        if (!ready(t)) { fail(); return; }
        update();
        TLRPC.Chat chat = getMessagesController().getChat(t.id);
        if (removing) {
            checkRemoval(t, chat);
            return;
        }
        if (!ChatObject.isChannel(chat)) {
            TLRPC.ChatFull info = getMessagesController().getChatFull(t.id);
            if (info != null && info.participants != null) {
                for (TLRPC.ChatParticipant member : info.participants.participants) {
                    if (member.user_id == botId && (!admin || member instanceof TLRPC.TL_chatParticipantAdmin)) {
                        complete(t, true);
                        return;
                    }
                }
            }
            apply(t);
            return;
        }
        TLRPC.TL_channels_getParticipant request = new TLRPC.TL_channels_getParticipant();
        request.channel = MessagesController.getInputChannel(chat);
        request.participant = getMessagesController().getInputPeer(botId);
        getConnectionsManager().sendRequest(request, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (guard.error(error)) { fail(); return; }
            if (stopping || !active) { finishBatch(); return; }
            if (response instanceof TLRPC.TL_channels_channelParticipant) {
                TLRPC.ChannelParticipant p = ((TLRPC.TL_channels_channelParticipant) response).participant;
                if (p == null || p instanceof TLRPC.TL_channelParticipantAdmin || p instanceof TLRPC.TL_channelParticipantCreator
                        || p instanceof TLRPC.TL_channelParticipantBanned || !admin && !(p instanceof TLRPC.TL_channelParticipantLeft)) {
                    complete(t, true);
                    return;
                }
            } else if (error == null || !"USER_NOT_PARTICIPANT".equals(error.text)) {
                fail();
                return;
            }
            apply(t);
        }));
    }

    private void skipRemoval(Target t, int reason) {
        removalSkips.append("\n").append(t.title).append(" — ").append(text(reason));
        complete(t, true);
    }

    private void checkRemoval(Target t, TLRPC.Chat chat) {
        org.telegram.tgnet.TLObject query;
        if (ChatObject.isChannel(chat)) {
            TLRPC.TL_channels_getParticipant q = new TLRPC.TL_channels_getParticipant();
            q.channel = MessagesController.getInputChannel(chat);
            q.participant = getMessagesController().getInputPeer(botId);
            query = q;
        } else {
            TLRPC.TL_messages_getFullChat q = new TLRPC.TL_messages_getFullChat();
            q.chat_id = t.id;
            query = q;
        }
        getConnectionsManager().sendRequest(query, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (guard.error(error)) { fail(); return; }
            if (stopping || !active) { finishBatch(); return; }
            if (!ready(t)) { fail(); return; }
            if (error != null) {
                if ("USER_NOT_PARTICIPANT".equals(error.text)) skipRemoval(t, R.string.YGramBotAbsent);
                else fail();
                return;
            }
            boolean member = false, administrator = false, editable = false;
            if (response instanceof TLRPC.TL_channels_channelParticipant) {
                TLRPC.ChannelParticipant p = ((TLRPC.TL_channels_channelParticipant) response).participant;
                member = p != null && org.telegram.messenger.ygram.BatchPolicy.matches(botId,
                        org.telegram.messenger.DialogObject.getPeerDialogId(p.peer), p.user_id) && !(p instanceof TLRPC.TL_channelParticipantLeft)
                        && !(p instanceof TLRPC.TL_channelParticipantBanned) && !(p instanceof TLRPC.TL_channelParticipantCreator);
                administrator = p instanceof TLRPC.TL_channelParticipantAdmin;
                editable = administrator && (chat.creator || p.can_edit) && ChatObject.canAddAdmins(chat);
            } else if (response instanceof TLRPC.TL_messages_chatFull) {
                TLRPC.ChatFull info = ((TLRPC.TL_messages_chatFull) response).full_chat;
                if (info == null || info.id != t.id || info.participants == null) { fail(); return; }
                for (TLRPC.ChatParticipant p : info.participants.participants) {
                    if (p.user_id != botId) continue;
                    member = !(p instanceof TLRPC.TL_chatParticipantCreator);
                    administrator = p instanceof TLRPC.TL_chatParticipantAdmin;
                    editable = chat.creator;
                    break;
                }
            } else { fail(); return; }
            if (!org.telegram.messenger.ygram.BatchPolicy.remove(member, administrator, editable, includeAdmins)) {
                skipRemoval(t, !member ? R.string.YGramBotAbsent : !includeAdmins
                        ? R.string.YGramBotExclude : R.string.YGramBotProtected);
                return;
            }
            removeBot(t, chat);
        }));
    }

    private void removeBot(Target t, TLRPC.Chat chat) {
        if (!ready(t)) { fail(); return; }
        org.telegram.tgnet.TLObject request;
        if (ChatObject.isChannel(chat)) {
            TLRPC.TL_channels_editBanned kick = new TLRPC.TL_channels_editBanned();
            kick.channel = MessagesController.getInputChannel(chat);
            kick.participant = getMessagesController().getInputPeer(botId);
            kick.banned_rights = new TLRPC.TL_chatBannedRights();
            kick.banned_rights.view_messages = true;
            request = kick;
        } else {
            TLRPC.TL_messages_deleteChatUser kick = new TLRPC.TL_messages_deleteChatUser();
            kick.chat_id = t.id;
            kick.user_id = getMessagesController().getInputUser(getMessagesController().getUser(botId));
            kick.revoke_history = false;
            request = kick;
        }
        getConnectionsManager().sendRequest(request, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (guard.error(error)) { fail(); return; }
            if (error != null || !(response instanceof TLRPC.Updates) || !valid()) { fail(); return; }
            getMessagesController().processUpdates((TLRPC.Updates) response, false);
            complete(t, false);
        }));
    }

    private void apply(Target t) {
        if (!ready(t)) { fail(); return; }
        TLRPC.User bot = getMessagesController().getUser(botId);
        if (admin) {
            getMessagesController().setUserAdminRole(t.id, bot, t.rights, null,
                    ChatObject.isChannelAndNotMegaGroup(getMessagesController().getChat(t.id)), this,
                    true, true, null, () -> complete(t, false), error -> { guard.error(error); fail(); return false; });
        } else {
            getMessagesController().addUserToChat(t.id, bot, 0, null, this, true,
                    () -> complete(t, false), error -> { guard.error(error); fail(); return false; }, invited -> {
                        if (invited != null && !invited.missing_invitees.isEmpty()) fail();
                    });
        }
    }
    private void fail() {
        if (!running) return;
        failed++;
        finishBatch();
    }
    private void complete(Target t, boolean skip) {
        if (!running) return;
        selected.remove(t.id);
        if (skip) skipped++; else updated++;
        update();
        AndroidUtilities.runOnUIThread(this::next, 450);
    }
}

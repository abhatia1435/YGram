package org.telegram.ui.ygram;

import android.app.Activity;
import android.widget.Toast;
import org.telegram.messenger.*;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import java.util.*;

public final class UnbanSelection {
    private final BaseFragment host;
    private final Activity activity;
    private final long chat, owner;
    private final Runnable refresh;
    private final LinkedHashMap<Long,String> names = new LinkedHashMap<>();
    private AlertDialog progress;
    private final BatchGuard guard;
    private boolean cancelled;
    private int offset;

    public UnbanSelection(BaseFragment host, long chat, Runnable refresh) {
        this.host = host;
        guard = new BatchGuard(host.getCurrentAccount());
        this.chat = chat;
        this.refresh = refresh;
        activity = host.getParentActivity();
        owner = host.getUserConfig().getClientUserId();
    }

    private boolean valid() {
        return !cancelled && host.getParentActivity() == activity && activity != null && !activity.isDestroyed()
                && !host.isPaused() && host.getCurrentAccount() == UserConfig.selectedAccount
                && owner != 0 && owner == host.getUserConfig().getClientUserId()
                && ChatObject.canBlockUsers(host.getMessagesController().getChat(chat));
    }

    private void progress() {
        progress = new AlertDialog.Builder(activity, host.getResourceProvider()).setBlurredBackground(false).setDimAlpha(0.18f)
                .setTitle(activity.getString(R.string.YGramUnban))
                .setMessage(LocaleController.getString(R.string.Loading))
                .setNegativeButton(LocaleController.getString(R.string.Cancel), (d,w) -> cancelled = true).create();
        progress.setOnCancelListener(d -> cancelled = true);
        host.showDialog(progress);
    }

    private void load() {
        if (!valid()) return;
        if (offset == 0) progress();
        TLRPC.TL_channels_getParticipants req = new TLRPC.TL_channels_getParticipants();
        req.channel = host.getMessagesController().getInputChannel(chat);
        req.filter = new TLRPC.TL_channelParticipantsKicked();
        req.filter.q = "";
        req.offset = offset;
        req.limit = 200;
        if (!guard.ready()) { progress.dismiss(); return; }
        host.getConnectionsManager().sendRequest(req, (response,error) -> AndroidUtilities.runOnUIThread(() -> {
            if (!valid()) return;
            if (guard.error(error)) { progress.dismiss(); return; }
            if (!(response instanceof TLRPC.TL_channels_channelParticipants)) {
                progress.dismiss();
                Toast.makeText(activity,R.string.YGramUnbanStop,Toast.LENGTH_LONG).show();
                return;
            }
            TLRPC.TL_channels_channelParticipants page = (TLRPC.TL_channels_channelParticipants) response;
            MessagesController mc = host.getMessagesController();
            mc.putUsers(page.users, false);
            mc.putChats(page.chats, false);
            int old = names.size();
            for (TLRPC.ChannelParticipant participant : page.participants) {
                long id = DialogObject.getPeerDialogId(participant.peer);
                if (id > 0 && mc.getUser(id) != null) names.put(id, UserObject.getUserName(mc.getUser(id)));
                if (id < 0 && mc.getChat(-id) != null) names.put(id, mc.getChat(-id).title);
            }
            offset += page.participants.size();
            if (offset < page.count && names.size() > old) { load(); return; }
            progress.dismiss();
            if (names.isEmpty()) Toast.makeText(activity,R.string.YGramUnbanEmpty,Toast.LENGTH_SHORT).show();
            else choose();
        }));
    }

    private void choose() {
        if (allLoaded != null && valid()) allLoaded.run(new ArrayList<>(names.keySet()));
    }

    private Utilities.Callback<ArrayList<Long>> allLoaded;

    public void selectAll(Utilities.Callback<ArrayList<Long>> callback) {
        allLoaded = callback;
        load();
    }

    public void confirm(java.util.Collection<Long> selection) {
        if (!valid() || selection.isEmpty()) return;
        ArrayList<Long> ids = new ArrayList<>(selection);
        host.showDialog(new AlertDialog.Builder(activity,host.getResourceProvider()).setBlurredBackground(false).setDimAlpha(0.18f)
                .setTitle(activity.getString(R.string.YGramUnban))
                .setMessage(activity.getString(R.string.YGramUnbanInfo,ids.size()))
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                .setPositiveButton(activity.getString(R.string.YGramUnban), (confirm,button) -> {
                    if (valid() && guard.begin(ids.size())) { progress(); apply(ids,0); }
                }).create());
    }

    private void apply(ArrayList<Long> ids, int index) {
        if (!valid() || !guard.ready()) { guard.end(); return; }
        TLRPC.TL_channels_getParticipant lookup = new TLRPC.TL_channels_getParticipant();
        lookup.channel = host.getMessagesController().getInputChannel(chat);
        lookup.participant = host.getMessagesController().getInputPeer(ids.get(index));
        host.getConnectionsManager().sendRequest(lookup, (result, error) -> AndroidUtilities.runOnUIThread(() -> {
            guard.error(error);
            TLRPC.ChannelParticipant p = result instanceof TLRPC.TL_channels_channelParticipant
                    ? ((TLRPC.TL_channels_channelParticipant) result).participant : null;
            if (!valid() || error != null || !(p instanceof TLRPC.TL_channelParticipantBanned)
                    || p.peer == null || DialogObject.getPeerDialogId(p.peer) != ids.get(index)
                    || p.banned_rights == null || !p.banned_rights.view_messages) {
                guard.end();
                if (valid()) {
                    progress.dismiss();
                    refresh.run();
                    Toast.makeText(activity, R.string.YGramUnbanStop, Toast.LENGTH_LONG).show();
                }
                return;
            }
            unban(ids, index);
        }));
    }

    private void unban(ArrayList<Long> ids, int index) {
        progress.setMessage(index + " / " + ids.size());
        TLRPC.TL_channels_editBanned req = new TLRPC.TL_channels_editBanned();
        req.participant = host.getMessagesController().getInputPeer(ids.get(index));
        req.channel = host.getMessagesController().getInputChannel(chat);
        req.banned_rights = new TLRPC.TL_chatBannedRights();
        host.getConnectionsManager().sendRequest(req, (response,error) -> {
            guard.error(error);
            boolean ok = error == null && response instanceof TLRPC.Updates;
            if (ok) host.getMessagesController().processUpdates((TLRPC.Updates)response,false);
            AndroidUtilities.runOnUIThread(() -> {
                int done = ok ? index + 1 : index;
                if (ok && done < ids.size() && valid()) { apply(ids,done); return; }
                guard.end();
                if (host.getParentActivity() != activity || activity.isDestroyed()) return;
                progress.dismiss();
                refresh.run();
                Toast.makeText(activity,activity.getString(R.string.YGramUnbanResult,done,ids.size()),Toast.LENGTH_LONG).show();
            }, 350);
        });
    }
}

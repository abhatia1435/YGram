package org.telegram.ui.ygram;

import android.content.Context;
import android.view.View;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Cells.ProfileSearchCell;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;

/** Only participants from the current chat, never search results from other chats. */
public final class MemberSelection extends UniversalFragment {
    private final LinkedHashMap<Long, TLObject> people = new LinkedHashMap<>();
    private final LinkedHashSet<Long> selected = new LinkedHashSet<>();
    private final long chatId, owner;
    private final BatchGuard guard;
    private boolean running;
    private int generation;

    public MemberSelection(int account, TLRPC.Chat chat, List<? extends TLObject> rows, long first) {
        setCurrentAccount(account);
        chatId = chat.id;
        owner = getUserConfig().getClientUserId();
        guard = new BatchGuard(account);
        for (TLObject row : rows) {
            if (row instanceof TLRPC.TL_chatChannelParticipant)
                row = ((TLRPC.TL_chatChannelParticipant) row).channelParticipant;
            long id = row instanceof TLRPC.ChannelParticipant ? MessageObject.getPeerId(((TLRPC.ChannelParticipant) row).peer)
                    : row instanceof TLRPC.ChatParticipant ? ((TLRPC.ChatParticipant) row).user_id : 0;
            if (id > 0 && id != owner && editable(row, chat)) people.put(id, row);
        }
        if (people.containsKey(first)) selected.add(first);
    }

    private boolean editable(TLObject row, TLRPC.Chat chat) {
        if (chat == null || !ChatObject.canBlockUsers(chat)) return false;
        if (row instanceof TLRPC.TL_channelParticipantAdmin)
            return ChatObject.canAddAdmins(chat) && ((TLRPC.ChannelParticipant) row).can_edit;
        if (row instanceof TLRPC.TL_chatParticipantAdmin) return chat.creator;
        return row instanceof TLRPC.TL_channelParticipant || row instanceof TLRPC.TL_chatParticipant;
    }

    private boolean valid() {
        return owner != 0 && currentAccount == UserConfig.selectedAccount && getUserConfig().getClientUserId() == owner
                && !isPaused() && getParentActivity() != null && !getMessagesController().isFrozen();
    }

    @Override protected boolean useSimpleActionBar() { return true; }
    @Override public boolean isSupportEdgeToEdge() { return true; }
    @Override protected RecyclerListView getListViewForSimpleGlass() { return listView; }
    @Override protected CharSequence getTitle() {
        return org.telegram.messenger.ApplicationLoader.applicationContext.getString(R.string.YGramSelectMembers);
    }

    @Override public View createView(Context context) {
        setHasOwnBackground(true);
        fragmentView = super.createView(context);
        listView.setSections();
        listView.setSectionsDrawBackground(true);
        View remove = simpleActionBar.createMenu().addItem(-22, R.drawable.msg_remove);
        remove.setContentDescription(context.getString(R.string.YGramRemoveMembers));
        if (android.os.Build.VERSION.SDK_INT >= 26) remove.setTooltipText(remove.getContentDescription());
        remove.setOnClickListener(v -> confirm());
        return fragmentView;
    }

    @Override protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        int index = 0;
        for (long id : people.keySet()) {
            TLRPC.User user = getMessagesController().getUser(id);
            if (user != null) items.add(UItem.asProfileCell(user).setId(++index).setChecked(selected.contains(id)));
        }
    }

    @Override protected void onClick(UItem item, View view, int position, float x, float y) {
        if (running || !(item.object instanceof TLRPC.User)) return;
        long id = ((TLRPC.User) item.object).id;
        if (!selected.remove(id)) selected.add(id);
        item.checked = selected.contains(id);
        if (view instanceof ProfileSearchCell) ((ProfileSearchCell) view).setChecked(item.checked, true);
        simpleActionBar.setTitle(getTitle() + " (" + selected.size() + ")");
    }

    @Override protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        onClick(item, view, position, x, y);
        return true;
    }

    private void confirm() {
        if (!valid() || running || selected.isEmpty()) return;
        TLRPC.Chat chat = getMessagesController().getChat(chatId);
        if (chat == null || !ChatObject.canBlockUsers(chat)) return;
        ArrayList<Long> ids = new ArrayList<>(selected);
        StringBuilder message = new StringBuilder(getContext().getString(R.string.YGramRemoveReview, ids.size(), chat.title));
        for (long id : ids) {
            TLRPC.User user = getMessagesController().getUser(id);
            if (user == null || !editable(people.get(id), chat)) return;
            message.append("\n").append(UserObject.getUserName(user)).append("  #").append(id);
        }
        AlertDialog dialog = new AlertDialog.Builder(getParentActivity(), getResourceProvider()).setBlurredBackground(false).setDimAlpha(.18f)
                .setTitle(getContext().getString(R.string.YGramRemoveMembers)).setMessage(message)
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                .setPositiveButton(LocaleController.getString(R.string.Remove), (d, w) -> {
                    if (!valid() || running || !guard.begin(ids.size())) return;
                    running = true;
                    next(ids, 0, ++generation);
                }).create();
        dialog.redPositive();
        showDialog(dialog);
    }

    private void next(ArrayList<Long> ids, int index, int token) {
        if (token != generation || !running) return;
        if (!valid() || index == ids.size() || !guard.ready()) {
            finish(ids.size(), index);
            return;
        }
        long id = ids.get(index);
        TLRPC.InputPeer peer = getMessagesController().getInputPeer(id);
        if (id <= 0 || id == owner || !(peer instanceof TLRPC.TL_inputPeerUser) || peer.user_id != id ||
                !editable(people.get(id), getMessagesController().getChat(chatId))) {
            finish(ids.size(), index);
            return;
        }
        simpleActionBar.setTitle(getContext().getString(R.string.YGramBatchProgress, index + 1, ids.size()));
        getMessagesController().deleteParticipantFromChat(chatId, peer, false, false, false, () -> {
            if (generation != token) return;
            selected.remove(id);
            people.remove(id);
            AndroidUtilities.runOnUIThread(() -> next(ids, index + 1, token), 500);
        }, error -> {
            guard.error(error);
            if (generation == token) finish(ids.size(), index);
        });
    }

    private void finish(int total, int count) {
        guard.end();
        running = false;
        if (!valid()) return;
        android.widget.Toast.makeText(getContext(), getContext().getString(R.string.YGramRemoveResult, count, total),
                android.widget.Toast.LENGTH_LONG).show();
        if (total == count) finishFragment();
        else {
            simpleActionBar.setTitle(getTitle());
            listView.adapter.update(false);
        }
    }

    @Override public void onPause() {
        if (running) {
            generation++;
            running = false;
            guard.end();
        }
        super.onPause();
    }
}

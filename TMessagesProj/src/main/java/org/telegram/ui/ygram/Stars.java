package org.telegram.ui.ygram;

import android.content.SharedPreferences;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.ygram.StarRef;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.BulletinFactory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Map;

public final class Stars {
    private Stars() {}

    private static String key(MessageObject message) {
        return StarRef.key(UserConfig.getInstance(message.currentAccount).getClientUserId(),
                message.getDialogId(), message.getId());
    }

    public static boolean contains(MessageObject message) {
        return UserConfig.getInstance(message.currentAccount).getStarPreferences().contains(key(message));
    }

    public static void toggle(ChatActivity chat, MessageObject message) {
        if (chat.getCurrentAccount() != UserConfig.selectedAccount || chat.getContext() == null ||
                chat.getUserConfig().getClientUserId() == 0 || message.currentAccount != chat.getCurrentAccount()) return;
        boolean remove = contains(message);
        SharedPreferences.Editor edit = chat.getUserConfig().getStarPreferences().edit();
        if (remove) {
            edit.remove(key(message));
            removePin(chat.getUserConfig().getStarPreferences(), edit, chat.getUserConfig().getClientUserId(), key(message));
        }
        else edit.putString(key(message), new StarRef(message.getDialogId(), message.getId(),
                System.currentTimeMillis(), "").value());
        edit.apply();
        android.graphics.drawable.Drawable glyph = chat.getContext()
                .getDrawable(remove ? R.drawable.msg_unfave : R.drawable.msg_fave).mutate();
        glyph.setTint(org.telegram.ui.ActionBar.Theme.getColor(org.telegram.ui.ActionBar.Theme.key_undo_infoColor));
        android.graphics.drawable.Drawable icon = new android.graphics.drawable.InsetDrawable(glyph, org.telegram.messenger.AndroidUtilities.dp(6));
        String text = chat.getContext().getString(remove ? R.string.YGramRemoved : R.string.YGramStarred);
        if (remove) BulletinFactory.of(chat).createSimpleBulletin(icon, text).show();
        else BulletinFactory.of(chat).createSimpleBulletin(icon, text, chat.getContext().getString(R.string.YGramStarShort),
                () -> chat.presentFragment(new StarredMessagesActivity())).show();
    }

    static void removePin(SharedPreferences prefs, SharedPreferences.Editor editor, long owner, String key) {
        String index = StarRef.pinsKey(owner);
        java.util.Set<String> pins = new java.util.HashSet<>(prefs.getStringSet(index, Collections.emptySet()));
        if (pins.remove(key)) editor.putStringSet(index, pins);
    }

    static ArrayList<StarRef> list(UserConfig config, long owner) {
        java.util.Set<String> pins = config.getStarPreferences().getStringSet(StarRef.pinsKey(owner), Collections.emptySet());
        ArrayList<StarRef> result = new ArrayList<>();
        for (Map.Entry<String, ?> entry : config.getStarPreferences().getAll().entrySet()) {
            StarRef ref = StarRef.parse(owner, entry.getKey(), entry.getValue());
            if (ref != null) result.add(pins.contains(entry.getKey())
                    ? new StarRef(ref.dialog, ref.message, ref.added, ref.category, 1) : ref);
        }
        Collections.sort(result, StarRef::compare);
        return result;
    }
}

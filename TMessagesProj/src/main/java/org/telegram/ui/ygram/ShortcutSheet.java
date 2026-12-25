package org.telegram.ui.ygram;

import android.content.Context;
import android.widget.LinearLayout;

import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBarMenuSubItem;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.Components.LayoutHelper;

/** One choice per row so long labels and vertical scrolling never compete with a slider. */
public final class ShortcutSheet {
    private static final String KEY = "ygram_left_shortcut";

    private ShortcutSheet() {}

    private static boolean allowed(int id) {
        if (id == 2) return org.telegram.messenger.ygram.YGramOption.STARRED.enabled();
        if (id == 3) return org.telegram.messenger.ygram.YGramOption.ACTIVITY.enabled();
        return id == 0 || id == 1;
    }

    public static int selected() {
        int stored = MessagesController.getGlobalMainSettings().getInt(KEY, 0);
        return allowed(stored) ? stored : 0;
    }

    private static int label(int id, boolean news) {
        switch (id) {
            case 1: return R.string.YGramSavedShort;
            case 2: return R.string.YGramStarShort;
            case 3: return R.string.YGramActivity;
            default: return news ? R.string.YGramNews : R.string.YGramStandard;
        }
    }

    public static String current(Context context, boolean news) {
        return context.getString(label(selected(), news));
    }

    public static void show(BaseFragment host, boolean news) {
        Context context = host.getParentActivity();
        if (context == null || host.isPaused()) return;
        int current = selected();
        int[] icons = {news ? R.drawable.msg_channel : R.drawable.msg_contacts,
                R.drawable.ygram_saved_outline, R.drawable.ygram_star_outline, R.drawable.msg_notifications};
        LinearLayout options = new LinearLayout(context);
        options.setOrientation(LinearLayout.VERTICAL);
        BottomSheet sheet = new BottomSheet.Builder(context, false, host.getResourceProvider())
                .setTitle(context.getString(R.string.YGramLeft)).setCustomView(options).create();
        int[] pending = {-1};
        for (int i = 0; i < icons.length; i++) {
            if (!allowed(i)) continue;
            final int choice = i;
            ActionBarMenuSubItem row = new ActionBarMenuSubItem(context, 2, false, false, host.getResourceProvider());
            row.setTextAndIcon(context.getString(label(i, news)), icons[i]);
            row.setChecked(current == i);
            row.setOnClickListener(v -> {
                pending[0] = choice;
                sheet.dismiss();
            });
            options.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 52));
        }
        host.showDialog(sheet, dialog -> {
            int choice = pending[0];
            if (choice < 0 || choice == selected() || host.isPaused() || host.getParentActivity() != context) return;
            RestartPrompt.show(host, R.string.YGramBar, R.string.YGramLayoutRestartInfo,
                    () -> MessagesController.getGlobalMainSettings().edit().putInt(KEY, choice).apply());
        });
    }
}
package org.telegram.ui.ygram;

import android.content.Context;
import org.telegram.ui.ActionBar.Theme;

import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;


public final class ChatTitle {
    public static final String TITLE = "ygram_chats_title";
    public static String title() {
        return MessagesController.getGlobalMainSettings().getString(TITLE, "");
    }

    public static void chooseTitle(org.telegram.ui.ActionBar.BaseFragment host) {
        Context c = host.getContext();
        String custom = c.getString(R.string.YGramCustomTitle);
        host.showDialog(new AlertDialog.Builder(c, host.getResourceProvider()).setBlurredBackground(false).setDimAlpha(.18f)
                .setTitle(c.getString(R.string.YGramChatsTitle))
                .setItems(new CharSequence[]{"YGram", "Telegram", custom}, (dialog, index) -> {
                    if (index != 2) {
                        save(host, index == 0 ? "" : "Telegram");
                        return;
                    }
                    android.widget.EditText field = new android.widget.EditText(c);
                    field.setSingleLine();
                    field.setHint(custom);
                    field.setTextColor(org.telegram.ui.ActionBar.Theme.getColor(org.telegram.ui.ActionBar.Theme.key_dialogTextBlack, host.getResourceProvider()));
                    field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(22)});
                    field.setText(title());
                    field.selectAll();
                    host.showDialog(new AlertDialog.Builder(c, host.getResourceProvider()).setBlurredBackground(false).setDimAlpha(.18f).setTitle(custom)
                            .setView(field).setPositiveButton(org.telegram.messenger.LocaleController.getString(R.string.Apply), (d, i) -> save(host, field.getText().toString().trim()))
                            .setNegativeButton(org.telegram.messenger.LocaleController.getString(R.string.Cancel), null).create());
                }).create());
    }

    private static void save(org.telegram.ui.ActionBar.BaseFragment host, String text) {
        RestartPrompt.show(host, R.string.YGramChatsTitle, R.string.YGramRestartInfo,
                () -> MessagesController.getGlobalMainSettings().edit().putString(TITLE, text).apply());
    }
}

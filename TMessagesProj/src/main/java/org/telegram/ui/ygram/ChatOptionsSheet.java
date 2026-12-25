package org.telegram.ui.ygram;

import android.content.Context;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;

import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.ygram.YGramOption;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.SlideChooseView;

public final class ChatOptionsSheet {
    private ChatOptionsSheet() {}

    public static BottomSheet menu(org.telegram.ui.ActionBar.BaseFragment host, Context context, Theme.ResourcesProvider theme) {
        LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        row(list, theme, R.string.YGramSaveMessage, YGramOption.MENU_SAVE, true);
        if (YGramOption.STARRED.enabled()) row(list, theme, R.string.YGramStar, YGramOption.MENU_STAR, true);
        row(list, theme, R.string.YGramSelectText, YGramOption.MENU_SELECT, true);
        row(list, theme, R.string.YGramCopyPhoto, YGramOption.MENU_COPY_PHOTO, true);
        row(list, theme, R.string.YGramQuickForward, YGramOption.QUICK_FORWARD, true);
        row(list, theme, R.string.YGramHideForwardName, YGramOption.HIDE_FORWARD_NAME, true);
        TextCell order = new TextCell(context, theme);
        order.setTextAndIcon(context.getString(R.string.YGramMessageMenuOrder), R.drawable.msg_reorder, false);
        order.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector, theme), 2));
        list.addView(order, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        NestedScrollView scroll = new NestedScrollView(context);
        scroll.addView(list, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        BottomSheet sheet = new BottomSheet.Builder(context, false, theme).setTitle(context.getString(R.string.YGramMessageMenu))
                .setCustomView(scroll).create();
        sheet.setCanDismissWithSwipe(false);
        order.setOnClickListener(v -> {
            v.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK);
            sheet.setOnDismissListener(dialog -> {
                if (!host.isPaused() && host.getParentActivity() != null) {
                    host.presentFragment(new MessageMenuOrder());
                }
            });
            sheet.dismiss();
        });
        return sheet;
    }

    private static void row(LinearLayout list, Theme.ResourcesProvider theme, int label, YGramOption option, boolean divider) {
        TextCheckCell cell = new TextCheckCell(list.getContext(), theme);
        cell.setTextAndCheck(list.getContext().getString(label), option.enabled(), divider);
        cell.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector, theme), 2));
        cell.setOnClickListener(v -> cell.setChecked(SharedConfig.toggleYGramOption(option)));
        list.addView(cell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    public static BottomSheet gifs(Context context, Theme.ResourcesProvider theme, Runnable changed) {
        SlideChooseView steps = new SlideChooseView(context, theme);
        steps.setOptions(SharedConfig.ygramGifStep, "60%", "70%", "80%", "90%", "100%", "110%");
        steps.setCallback(index -> {
            SharedConfig.setGifStep(index);
            changed.run();
        });
        LinearLayout content = new LinearLayout(context);
        content.addView(steps, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 80));
        return new BottomSheet.Builder(context, false, theme).setTitle(context.getString(R.string.YGramGifSize))
                .setCustomView(content).create();
    }

    public static BottomSheet stickers(Context context, int account, Theme.ResourcesProvider theme, Runnable changed) {
        LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        FrameLayout frame = new FrameLayout(context);
        list.addView(frame, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 176));
        TLRPC.Document sticker = MediaDataController.getInstance(account).getGreetingsSticker();
        if (sticker != null) {
            BackupImageView sample = new BackupImageView(context);
            sample.getImageReceiver().setCurrentAccount(account);
            sample.getImageReceiver().setAspectFit(true);
            sample.setImage(ImageLocation.getForDocument(sticker), "160_160", (android.graphics.drawable.Drawable) null, sticker);
            frame.addView(sample, LayoutHelper.createFrame(156, 156, Gravity.CENTER));
        } else {
            TextView sample = new TextView(context);
            sample.setGravity(Gravity.CENTER);
            sample.setTextSize(96);
            sample.setText("👋");
            frame.addView(sample, LayoutHelper.createFrame(156, 156, Gravity.CENTER));
        }
        SlideChooseView steps = new SlideChooseView(context, theme);
        steps.setOptions(SharedConfig.ygramStickerStep, "60%", "70%", "80%", "90%", "100%", "110%");
        steps.setCallback(index -> {
            SharedConfig.setStickerStep(index);
            resize(frame, index);
            changed.run();
        });
        resize(frame, SharedConfig.ygramStickerStep);
        list.addView(steps, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 72));
        return new BottomSheet.Builder(context, false, theme).setTitle(context.getString(R.string.YGramStickerSize))
                .setCustomView(list).create();
    }

    private static void resize(FrameLayout frame, int index) {
        float scale = YGramOption.stickerPercent(index) / 100f;
        frame.getChildAt(0).setScaleX(scale);
        frame.getChildAt(0).setScaleY(scale);
    }
}

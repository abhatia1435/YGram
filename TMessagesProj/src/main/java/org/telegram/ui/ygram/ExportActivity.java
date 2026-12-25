package org.telegram.ui.ygram;

import android.view.View;
import java.util.ArrayList;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.ygram.ExportBatch;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

/** A foreground export outlives its originating screen. Never hold its worker here. */
public final class ExportActivity extends UniversalFragment {
    private static final int STOP = 1, REVIEW = 2;
    private String token;
    private String status;
    private ExportBatch prior;
    private long owner;

    private String text(int key, Object... args) {
        return ApplicationLoader.applicationContext.getString(key, args);
    }

    @Override protected CharSequence getTitle() {
        return text(R.string.YGramOperations);
    }

    @Override public boolean onFragmentCreate() {
        owner = getUserConfig().getClientUserId();
        return owner != 0 && super.onFragmentCreate();
    }

    private boolean sameAccount() {
        return currentAccount == UserConfig.selectedAccount && getUserConfig().getClientUserId() == owner;
    }

    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            if (!sameAccount() || listView == null || isPaused()) return;
            ChatExport job = ChatExport.active.get();
            if (job == null || !job.ownsSession() || !job.token.equals(token) || !job.status().equals(status)) {
                listView.adapter.update(false);
            }
            if (job != null && job.ownsSession()) AndroidUtilities.runOnUIThread(this, 800);
        }
    };

    void started() {
        AndroidUtilities.cancelRunOnUIThread(refresh);
        refresh.run();
    }

    @Override public void onResume() {
        super.onResume();
        AndroidUtilities.cancelRunOnUIThread(refresh);
        refresh.run();
    }

    @Override public void onPause() {
        AndroidUtilities.cancelRunOnUIThread(refresh);
        super.onPause();
    }

    @Override public void onFragmentDestroy() {
        AndroidUtilities.cancelRunOnUIThread(refresh);
        super.onFragmentDestroy();
    }

    @Override protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        if (!sameAccount()) return;
        ChatExport job = ChatExport.active.get();
        if (job != null && job.ownsSession()) {
            token = job.token;
            status = job.status();
            items.add(UItem.asHeader(text(R.string.YGramExportChats)));
            items.add(UItem.asButton(STOP, text(R.string.Cancel)));
            items.add(UItem.asShadow(status));
            return;
        }
        token = status = null;
        prior = ChatExport.unfinished(currentAccount);
        if (prior != null && !prior.remaining(currentAccount, owner).isEmpty()) {
            items.add(UItem.asButton(REVIEW, R.drawable.msg_download, text(R.string.YGramRemaining)));
            items.add(UItem.asShadow(text(R.string.YGramBatchResult, prior.done(), prior.size())));
        } else {
            items.add(UItem.asShadow(text(R.string.YGramNoExports)));
        }
    }

    @Override protected void onClick(UItem item, View view, int position, float x, float y) {
        if (!sameAccount()) return;
        if (item.id == STOP) {
            ChatExport job = ChatExport.active.get();
            if (job != null && job.ownsSession() && job.token.equals(token)) job.cancel();
        } else if (item.id == REVIEW && prior != null && prior == ChatExport.unfinished(currentAccount)) {
            ChatExport.showBatch(this, prior.remaining(currentAccount, owner));
        }
    }

    @Override protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }
}

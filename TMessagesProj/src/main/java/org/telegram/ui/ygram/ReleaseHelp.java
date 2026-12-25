package org.telegram.ui.ygram;

import android.app.Activity;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;

public final class ReleaseHelp {
    private static final String BUG_FORM = "https://github.com/abhatia1435/YGram/issues/new?template=bug_report.md";

    private ReleaseHelp() {}

    public static void show(BaseFragment host, int title) {
        Activity activity = host.getParentActivity();
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        AlertDialog.Builder dialog = new AlertDialog.Builder(activity, host.getResourceProvider())
                .setBlurredBackground(false).setDimAlpha(0.18f).setTitle(activity.getString(title));
        if (title == R.string.YGramDiagnostics) {
            final String preview;
            try {
                PackageInfo app = activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0);
                String variant = activity.getPackageName().endsWith(".beta") ? "Beta" : "Release";
                preview = activity.getString(R.string.YGramDiagnosticPreview,
                        app.versionName, app.versionCode, Build.MODEL, Build.VERSION.RELEASE, variant);
            } catch (PackageManager.NameNotFoundException missing) {
                Toast.makeText(activity, LocaleController.getString(R.string.ErrorOccurred), Toast.LENGTH_SHORT).show();
                return;
            }
            dialog.setMessage(preview)
                    .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                    .setPositiveButton(LocaleController.getString(R.string.Copy), (d, which) -> {
                        boolean copied = AndroidUtilities.addToClipboard(preview);
                        if (!copied || Build.VERSION.SDK_INT < 33) {
                            Toast.makeText(activity, LocaleController.getString(copied ? R.string.TextCopied : R.string.ErrorOccurred), Toast.LENGTH_SHORT).show();
                        }
                    });
        } else if (title == R.string.YGramReport) {
            dialog.setMessage(activity.getString(R.string.YGramReportInfo))
                    .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                    .setPositiveButton(LocaleController.getString(R.string.Open), (d, which) -> Browser.openUrl(activity, BUG_FORM));
        } else {
            dialog.setMessage(activity.getString(title == R.string.YGramChanges ? R.string.YGramChangesInfo : R.string.YGramDisclosureInfo))
                    .setPositiveButton(LocaleController.getString(R.string.Close), null);
        }
        host.showDialog(dialog.create());
    }
}

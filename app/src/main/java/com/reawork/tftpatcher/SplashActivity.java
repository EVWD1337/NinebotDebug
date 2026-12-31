package com.reawork.tftpatcher;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.TextView;

public final class SplashActivity extends Activity {
    private static final String TAG = "NinebotUpdate";
    private static final long VERSION_CHECK_HARD_TIMEOUT_MS = 6000L;
    private static final int RELEASE_ANNOUNCEMENT_VERSION = 87;
    private static final String RELEASE_ANNOUNCEMENT_PREFS = "release_announcement";
    private static final String LAST_ANNOUNCED_VERSION = "last_announced_version";
    private boolean transitionStarted;
    private boolean introFinished;
    private boolean versionCheckFinished;
    private boolean versionCheckResolved;
    private boolean mainTransitionScheduled;
    private boolean waitingForBrowser;
    private boolean leftForBrowser;
    private View contentRoot;
    private GlitchSplashView introView;
    private ValueAnimator introAnimator;
    private float introProgress;
    private TextView startupStatus;
    private AppDialog updateDialog;
    private AppDialog releaseAnnouncementDialog;
    private StartupNoticeDialog noticeDialog;
    private String displayedNoticeIdentity = "";
    private String acknowledgedNoticeIdentity = "";
    private long noticeUnlockAt;
    private VersionChecker.UpdateInfo updateInfo;
    private final Runnable versionCheckTimeout = () -> finishVersionCheck(null);
    private final Runnable startIntro = this::startIntroAnimation;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) restoreStartupState(savedInstanceState);
        getWindow().setStatusBarColor(AppUi.BG);
        getWindow().setNavigationBarColor(AppUi.BG);
        contentRoot = createContentView();
        setContentView(contentRoot);
        contentRoot.post(startIntro);
        if (!versionCheckFinished) {
            contentRoot.postDelayed(versionCheckTimeout, VERSION_CHECK_HARD_TIMEOUT_MS);
            VersionChecker.check(this, this::finishVersionCheck);
        }
    }

    private View createContentView() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(AppUi.BG);
        introView = new GlitchSplashView(this);
        introView.setProgress(introProgress);
        root.addView(introView, new FrameLayout.LayoutParams(-1, -1));
        startupStatus = AppUi.text(this, "正在检查版本", 12, AppUi.MUTED);
        startupStatus.setGravity(Gravity.CENTER);
        startupStatus.setVisibility(View.INVISIBLE);
        FrameLayout.LayoutParams statusParams = new FrameLayout.LayoutParams(-1, dp(28), Gravity.BOTTOM);
        statusParams.setMargins(dp(24), 0, dp(24), dp(24));
        root.addView(startupStatus, statusParams);
        return root;
    }

    private void startIntroAnimation() {
        if (isFinishing() || isDestroyed()) return;
        if (introFinished || !ValueAnimator.areAnimatorsEnabled()) {
            finishIntro();
            return;
        }
        ValueAnimator animation = ValueAnimator.ofFloat(introProgress, 1f);
        animation.setDuration(Math.round(GlitchSplashView.DURATION_MS * (1f - introProgress)));
        animation.setInterpolator(new LinearInterpolator());
        animation.addUpdateListener(frame -> {
            introProgress = (float) frame.getAnimatedValue();
            introView.setProgress(introProgress);
        });
        animation.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator completed) {
                if (introAnimator != completed) return;
                introAnimator = null;
                finishIntro();
            }
        });
        introAnimator = animation;
        animation.start();
    }

    private void finishIntro() {
        introProgress = 1f;
        introView.setProgress(introProgress);
        introFinished = true;
        startupStatus.setVisibility(versionCheckFinished ? View.INVISIBLE : View.VISIBLE);
        continueAfterStartupChecks();
    }

    private void finishVersionCheck(VersionChecker.UpdateInfo info) {
        if (versionCheckResolved || transitionStarted || mainTransitionScheduled
                || isFinishing() || isDestroyed()) return;
        versionCheckResolved = true;
        if (noticeDialog != null && info != null
                && (!info.startupNotice.enabled
                || !info.startupNotice.identity().equals(displayedNoticeIdentity))) {
            noticeDialog.dismiss();
            noticeDialog = null;
        }
        versionCheckFinished = true;
        updateInfo = info != null ? info : VersionChecker.cachedInfo(this);
        contentRoot.removeCallbacks(versionCheckTimeout);
        startupStatus.setVisibility(View.INVISIBLE);
        continueAfterStartupChecks();
    }

    private void continueAfterStartupChecks() {
        if (!introFinished || !versionCheckFinished || transitionStarted || mainTransitionScheduled
                || waitingForBrowser || isFinishing() || isDestroyed()) return;
        if (updateInfo != null && updateInfo.startupNotice.enabled
                && !acknowledgedNoticeIdentity.equals(updateInfo.startupNotice.identity())) {
            showStartupNotice(updateInfo.startupNotice);
            return;
        }
        if (shouldShowReleaseAnnouncement()) {
            showReleaseAnnouncement();
            return;
        }
        if (updateInfo != null && updateInfo.updateAvailable) {
            showUpdateDialog(updateInfo);
            return;
        }
        mainTransitionScheduled = true;
        fadeIntoMain();
    }

    private void showStartupNotice(StartupNotice notice) {
        if (noticeDialog != null && noticeDialog.isShowing()) return;
        String identity = notice.identity();
        if (!identity.equals(displayedNoticeIdentity)) {
            displayedNoticeIdentity = identity;
            noticeUnlockAt = SystemClock.elapsedRealtime() + StartupNotice.LOCK_DURATION_MS;
        }
        noticeDialog = new StartupNoticeDialog(this, notice, noticeUnlockAt, () -> {
            acknowledgedNoticeIdentity = identity;
            noticeDialog = null;
            continueAfterStartupChecks();
        });
        noticeDialog.show();
    }

    private boolean shouldShowReleaseAnnouncement() {
        return BuildConfig.VERSION_CODE == RELEASE_ANNOUNCEMENT_VERSION
                && getSharedPreferences(RELEASE_ANNOUNCEMENT_PREFS, MODE_PRIVATE)
                .getInt(LAST_ANNOUNCED_VERSION, 0) < BuildConfig.VERSION_CODE;
    }

    private void showReleaseAnnouncement() {
        if (releaseAnnouncementDialog != null && releaseAnnouncementDialog.isShowing()) return;
        AppDialog dialog = new AppDialog.Builder(this)
                .setTitle(BuildConfig.VERSION_NAME + " 更新公告")
                .setMessage("更新 MZMIX2024 档位联动固件。\n"
                        + MzMixPowerPanelFirmware.LABEL + "与" + PBreathFirmware.LABEL + "需配套刷写。")
                .setPositiveButton("知道了", (ignored, which) -> {
                    getSharedPreferences(RELEASE_ANNOUNCEMENT_PREFS, MODE_PRIVATE).edit()
                            .putInt(LAST_ANNOUNCED_VERSION, BuildConfig.VERSION_CODE)
                            .apply();
                    releaseAnnouncementDialog = null;
                    continueAfterStartupChecks();
                })
                .setCancelable(false)
                .create();
        releaseAnnouncementDialog = dialog;
        dialog.setOnDismissListener(ignored -> {
            if (releaseAnnouncementDialog == dialog) releaseAnnouncementDialog = null;
        });
        dialog.show();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("displayedNotice", displayedNoticeIdentity);
        state.putString("acknowledgedNotice", acknowledgedNoticeIdentity);
        state.putLong("noticeUnlockAt", noticeUnlockAt);
        state.putBoolean("introFinished", introFinished);
        state.putFloat("introProgress", introProgress);
        state.putBoolean("versionCheckFinished", versionCheckFinished);
        if (updateInfo != null) {
            Bundle info = new Bundle();
            info.putBoolean("available", updateInfo.updateAvailable);
            info.putBoolean("force", updateInfo.force);
            info.putInt("code", updateInfo.remoteVersionCode);
            info.putString("name", updateInfo.remoteVersionName);
            info.putString("notes", updateInfo.releaseNotes);
            info.putString("url", updateInfo.downloadUrl);
            info.putBoolean("fd", updateInfo.startupNotice.enabled);
            info.putString("title", updateInfo.startupNotice.title);
            info.putString("content", updateInfo.startupNotice.content);
            info.putString("contact", updateInfo.startupNotice.contact);
            state.putBundle("updateInfo", info);
        }
    }

    private void restoreStartupState(Bundle state) {
        displayedNoticeIdentity = state.getString("displayedNotice", "");
        acknowledgedNoticeIdentity = state.getString("acknowledgedNotice", "");
        noticeUnlockAt = state.getLong("noticeUnlockAt", 0L);
        if (noticeUnlockAt - SystemClock.elapsedRealtime() > StartupNotice.LOCK_DURATION_MS) {
            noticeUnlockAt = SystemClock.elapsedRealtime() + StartupNotice.LOCK_DURATION_MS;
        }
        introFinished = state.getBoolean("introFinished", false);
        introProgress = introFinished ? 1f : state.getFloat("introProgress", 0f);
        versionCheckFinished = state.getBoolean("versionCheckFinished", false);
        versionCheckResolved = versionCheckFinished;
        Bundle info = state.getBundle("updateInfo");
        if (info != null) {
            StartupNotice notice = new StartupNotice(info.getBoolean("fd"), info.getString("title"),
                    info.getString("content"), info.getString("contact"));
            updateInfo = new VersionChecker.UpdateInfo(info.getBoolean("available"), info.getBoolean("force"),
                    info.getInt("code"), info.getString("name", ""), info.getString("notes", ""),
                    info.getString("url", ""), notice);
        }
    }

    private void showUpdateDialog(VersionChecker.UpdateInfo info) {
        if (updateDialog != null && updateDialog.isShowing()) return;
        AppDialog.Builder builder = new AppDialog.Builder(this)
                .setTitle("有新版本可用")
                .setMessage("当前 " + VersionChecker.currentVersionName(this) + "   →   " + info.remoteVersionName)
                .setPositiveButton("打开下载", null);
        if (info.force) builder.setCancelable(false);
        else {
            builder.setNegativeButton("稍后", (dialog, which) -> openMain());
            builder.setOnCancelListener(dialog -> openMain());
        }
        AppDialog dialog = builder.create();
        updateDialog = dialog;
        dialog.setOnDismissListener(dismissed -> {
            if (updateDialog == dialog) updateDialog = null;
        });
        dialog.setOnShowListener(shown -> dialog.getButton(AppDialog.BUTTON_POSITIVE)
                .setOnClickListener(button -> {
                    if (openDownload(info.downloadUrl)) dialog.dismiss();
                }));
        dialog.show();
    }

    private boolean openDownload(String url) {
        if (waitingForBrowser || transitionStarted || isFinishing() || isDestroyed()) return false;
        String downloadUrl = VersionChecker.normalizeDownloadUrl(url);
        if (downloadUrl.isEmpty()) {
            Log.w(TAG, "Missing or invalid HTTPS download URL");
            showDownloadError("下载链接暂不可用");
            return false;
        }
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl));
        intent.addCategory(Intent.CATEGORY_BROWSABLE);
        waitingForBrowser = true;
        leftForBrowser = false;
        try {
            Log.i(TAG, "Requesting an external browser for the update download");
            startActivity(intent);
            return true;
        } catch (ActivityNotFoundException error) {
            Log.w(TAG, "No browser can open the update download", error);
            showDownloadError("未找到浏览器");
        } catch (SecurityException error) {
            Log.w(TAG, "Browser launch was blocked", error);
            showDownloadError("暂时无法打开浏览器");
        }
        waitingForBrowser = false;
        leftForBrowser = false;
        return false;
    }

    private void showDownloadError(String message) {
        startupStatus.setText(message);
        startupStatus.setTextColor(AppUi.ERROR);
        startupStatus.setVisibility(View.VISIBLE);
        if (updateDialog != null) {
            updateDialog.setMessage(message);
            TextView action = updateDialog.getButton(AppDialog.BUTTON_POSITIVE);
            if (action != null) action.setText("重试下载");
        }
    }

    @Override protected void onPause() {
        super.onPause();
        if (waitingForBrowser) leftForBrowser = true;
    }
    @Override protected void onResume() {
        super.onResume();
        if (waitingForBrowser && leftForBrowser) {
            waitingForBrowser = false;
            leftForBrowser = false;
            openMain();
        }
    }
    @Override protected void onDestroy() {
        if (contentRoot != null) {
            contentRoot.removeCallbacks(startIntro);
            contentRoot.removeCallbacks(versionCheckTimeout);
            contentRoot.animate().cancel();
        }
        if (introAnimator != null) {
            ValueAnimator animation = introAnimator;
            introAnimator = null;
            animation.cancel();
        }
        if (updateDialog != null) {
            updateDialog.dismiss();
            updateDialog = null;
        }
        if (noticeDialog != null) {
            noticeDialog.dismiss();
            noticeDialog = null;
        }
        if (releaseAnnouncementDialog != null) {
            releaseAnnouncementDialog.dismiss();
            releaseAnnouncementDialog = null;
        }
        super.onDestroy();
    }
    private void fadeIntoMain() {
        if (!ValueAnimator.areAnimatorsEnabled()) {
            openMain();
            return;
        }
        contentRoot.animate().alpha(0f).setDuration(180)
                .setInterpolator(new DecelerateInterpolator()).withEndAction(this::openMain).start();
    }
    private void openMain() {
        if (transitionStarted || isFinishing() || isDestroyed()) return;
        transitionStarted = true;
        startActivity(new Intent(this, VehicleHandshakeActivity.class));
        overridePendingTransition(0, 0);
        finish();
    }
    private int dp(int value) { return AppUi.dp(this, value); }
}

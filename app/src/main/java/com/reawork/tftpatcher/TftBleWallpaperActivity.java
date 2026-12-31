package com.reawork.tftpatcher;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.IOException;
import java.util.HashSet;
import java.util.Set;

public final class TftBleWallpaperActivity extends Activity implements TftBleWallpaperLink.Listener {
    private static final int PICK_IMAGE = 1;
    private static final int CROP_IMAGE = 2;
    private static final int BLE_PERMISSIONS = 3;
    private static final int ENABLE_BLUETOOTH = 4;
    private static final String SAVED_IMAGE = "tft_ble_wallpaper_image";

    private final Set<BluetoothDevice> foundDevices = new HashSet<>();
    private TftBleWallpaperLink link;
    private TextView choose;
    private TextView scan;
    private TextView status;
    private TextView copyLog;
    private LinearLayout devices;
    private byte[] image;
    private boolean encoding;
    private boolean scanning;
    private boolean uploading;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(AppUi.BG);
        getWindow().setNavigationBarColor(AppUi.BG);
        link = new TftBleWallpaperLink(this, this);
        if (state != null) image = state.getByteArray(SAVED_IMAGE);

        LinearLayout root = AppUi.column(this);
        root.setBackgroundColor(AppUi.BG);
        root.setPadding(dp(24), dp(16), dp(24), dp(16));
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        UiIconView back = new UiIconView(this, "back", AppUi.TEXT);
        back.setPadding(dp(12), dp(12), dp(12), dp(12));
        back.setBackground(AppUi.shape(this, AppUi.SURFACE, 0, 16));
        back.setContentDescription("返回");
        back.setOnClickListener(view -> finish());
        header.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView title = AppUi.text(this, "TFT 蓝牙换图", 23, AppUi.TEXT);
        title.setTypeface(null, Typeface.BOLD);
        title.setPadding(dp(16), 0, 0, 0);
        header.addView(title);
        root.addView(header, new LinearLayout.LayoutParams(-1, dp(56)));

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout body = AppUi.column(this);
        body.setPadding(0, dp(24), 0, dp(16));
        choose = AppUi.button(this, "从相册选择", true);
        choose.setOnClickListener(view -> {
            stopScanning();
            if (!TftWallpaperAdjustActivity.openAlbum(this, PICK_IMAGE)) {
                showStatus("没有可用的相册。", true);
            }
        });
        addRow(body, choose, dp(52), 0);

        TextView hint = AppUi.text(this, "在仪表打开「设置 → 蓝牙换图」（90 秒），再扫描并点选仪表。", 14, AppUi.MUTED);
        addRow(body, hint, -2, dp(16));
        scan = AppUi.button(this, "扫描仪表", false);
        scan.setOnClickListener(view -> requestScan());
        addRow(body, scan, dp(52), dp(12));

        status = AppUi.text(this, "", 14, AppUi.MUTED);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.setVisibility(View.GONE);
        addRow(body, status, -2, dp(16));

        copyLog = AppUi.button(this, "复制诊断", false);
        copyLog.setVisibility(View.GONE);
        copyLog.setOnClickListener(view -> copyDiagnostics());
        addRow(body, copyLog, dp(48), dp(12));

        devices = AppUi.column(this);
        addRow(body, devices, -2, dp(8));
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        if (image != null) showStatus("图片已就绪。", false);
        updateActions();
    }

    private void requestScan() {
        if (image == null || encoding || uploading) return;
        String[] permissions = Build.VERSION.SDK_INT >= 31
                ? new String[]{Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT}
                : new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION};
        for (String permission : permissions) {
            if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(permissions, BLE_PERMISSIONS);
                return;
            }
        }
        startScan();
    }

    private void startScan() {
        if (image == null || encoding || uploading) return;
        if (!link.hasAdapter()) {
            showStatus("此设备不支持蓝牙。", true);
            return;
        }
        if (!link.isBluetoothEnabled()) {
            try {
                startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE), ENABLE_BLUETOOTH);
            } catch (ActivityNotFoundException error) {
                showStatus("请先打开手机蓝牙。", true);
            }
            return;
        }
        clearDevices();
        scanning = true;
        updateActions();
        showStatus("正在扫描仪表…", false);
        link.scan();
    }

    private void stopScanning() {
        link.stopScan();
        scanning = false;
        clearDevices();
        if (image != null) showStatus("图片已就绪。", false);
        updateActions();
    }

    private void clearDevices() {
        foundDevices.clear();
        devices.removeAllViews();
    }

    @Override
    public void onDevice(BluetoothDevice device, int rssi) {
        if (!foundDevices.add(device)) return;
        String label = "仪表 " + foundDevices.size() + " · " + rssi + " dBm · 上传";
        TextView row = AppUi.button(this, label, false);
        addRow(devices, row, dp(48), dp(8));
        row.setOnClickListener(view -> {
            if (image == null || encoding || uploading) return;
            stopScanning();
            uploading = true;
            copyLog.setVisibility(View.GONE);
            updateActions();
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            showStatus("正在连接仪表…", false);
            link.upload(device, image);
        });
    }

    @Override
    public void onScanFinished(String error) {
        scanning = false;
        updateActions();
        if (error != null) {
            showStatus(error, true);
        } else if (foundDevices.isEmpty()) {
            showStatus("未发现换图服务。请确认仪表已打开「蓝牙换图」。", true);
        } else {
            showStatus("点选仪表上传图片。", false);
        }
    }

    @Override
    public void onProgress(String stage, int percent) {
        showStatus(percent < 0 ? stage : stage + " · " + percent + "%", false);
    }

    @Override
    public void onUploadFinished(String error) {
        uploading = false;
        updateActions();
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        showStatus(error == null ? "背景已保存。" : error, error != null);
        copyLog.setText("复制诊断");
        copyLog.setVisibility(View.VISIBLE);
    }

    private void copyDiagnostics() {
        ClipboardManager clipboard = getSystemService(ClipboardManager.class);
        String log = link.diagnosticLog();
        if (clipboard == null || log.isEmpty()) return;
        clipboard.setPrimaryClip(ClipData.newPlainText("TFT 蓝牙换图诊断", log));
        copyLog.setText("已复制");
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == ENABLE_BLUETOOTH) {
            if (resultCode == RESULT_OK) startScan();
            else showStatus("请先打开手机蓝牙。", true);
            return;
        }
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (requestCode == PICK_IMAGE) {
            Intent adjust = new Intent(this, TftWallpaperAdjustActivity.class)
                    .setData(uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivityForResult(adjust, CROP_IMAGE);
        } else if (requestCode == CROP_IMAGE) {
            encodeImage(uri,
                    data.getFloatExtra(TftWallpaperAdjustActivity.EXTRA_CENTER_X, 0.5f),
                    data.getFloatExtra(TftWallpaperAdjustActivity.EXTRA_CENTER_Y, 0.5f),
                    data.getFloatExtra(TftWallpaperAdjustActivity.EXTRA_ZOOM, 1f));
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode != BLE_PERMISSIONS) return;
        if (results.length > 0) {
            for (int result : results) {
                if (result != PackageManager.PERMISSION_GRANTED) {
                    showStatus("请授予蓝牙扫描和连接所需权限。", true);
                    return;
                }
            }
            startScan();
        }
    }

    private void encodeImage(Uri uri, float centerX, float centerY, float zoom) {
        encoding = true;
        updateActions();
        showStatus("正在处理图片…", false);
        new Thread(() -> {
            try {
                byte[] packed = TftWallpaperImage.read(getContentResolver(), uri, centerX, centerY, zoom);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    encoding = false;
                    image = packed;
                    updateActions();
                    showStatus("图片已就绪。", false);
                });
            } catch (IOException | RuntimeException error) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    encoding = false;
                    updateActions();
                    showStatus("无法读取所选图片。", true);
                });
            }
        }, "tft-ble-wallpaper-image").start();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (image != null) state.putByteArray(SAVED_IMAGE, image);
    }

    @Override
    protected void onDestroy() {
        if (link != null) link.close();
        super.onDestroy();
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(R.anim.settings_page_back_enter, R.anim.settings_page_back_exit);
    }

    private void showStatus(String value, boolean error) {
        status.setVisibility(View.VISIBLE);
        status.setTextColor(error ? AppUi.ERROR : AppUi.MUTED);
        status.setText(value);
    }

    private void updateActions() {
        choose.setEnabled(!encoding && !uploading);
        choose.setText(image == null ? "从相册选择" : "更换图片");
        scan.setEnabled(image != null && !encoding && !uploading && !scanning);
        scan.setText(scanning ? "扫描中…" : "扫描仪表");
    }

    private void addRow(LinearLayout parent, View row, int height, int margin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, height);
        params.topMargin = margin;
        parent.addView(row, params);
    }

    private int dp(int value) {
        return AppUi.dp(this, value);
    }
}

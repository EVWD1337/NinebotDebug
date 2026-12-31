package com.reawork.tftpatcher;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.BluetoothStatusCodes;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelUuid;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Locale;
import java.util.UUID;

/** Connects to the TFT diagnostic service and displays its live snapshots. */
public final class TftDebugActivity extends Activity {
    private static final UUID SERVICE = UUID.fromString("0f8e808d-ae2d-4c13-b5e2-d5d24070d021");
    private static final UUID WRITE = UUID.fromString("0f8e808d-ae2d-4c13-b5e2-d5d24070d022");
    private static final UUID NOTIFY = UUID.fromString("0f8e808d-ae2d-4c13-b5e2-d5d24070d023");
    private static final UUID CCCD = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
    private static final ParcelUuid ADVERTISED_SERVICE = new ParcelUuid(SERVICE);
    private static final int PERMISSION_REQUEST = 7421;
    private static final long POLL_INTERVAL_MS = 350;
    private static final long REQUEST_TIMEOUT_MS = 6_000;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ArrayList<BluetoothDevice> devices = new ArrayList<>();
    private BluetoothAdapter adapter;
    private BluetoothLeScanner scanner;
    private BluetoothGatt gatt;
    private BluetoothGattCharacteristic tx;
    private BluetoothGattCharacteristic rx;
    private BluetoothGattDescriptor cccd;
    private TextView status;
    private LinearLayout devicesView;
    private TextView snapshotView;
    private TextView action;
    private boolean scanning;
    private boolean pairingRequested;
    private Runnable afterPairing;
    private int token;
    private enum Stage { CONNECT, DISCOVER, MTU, SUBSCRIBE, START, SNAPSHOT, STOP }
    private Stage stage;
    private boolean writeConfirmed;
    private byte[] reply;
    private final Runnable deadline = () -> fail("等待仪表响应超时");

    private final Runnable poll = () -> send(Stage.SNAPSHOT, TftDebugProtocol.snapshot(token));

    private final Runnable scanDeadline = this::stopScan;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(AppUi.BG);
        getWindow().setNavigationBarColor(AppUi.BG);
        setContentView(createContent());
        requestPermissionsThenScan();
    }

    private View createContent() {
        LinearLayout root = AppUi.column(this);
        root.setBackgroundColor(AppUi.BG);
        root.setPadding(dp(24), dp(16), dp(24), dp(20));

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        UiIconView back = new UiIconView(this, "back", AppUi.TEXT);
        back.setPadding(dp(12), dp(12), dp(12), dp(12));
        back.setBackground(AppUi.shape(this, AppUi.SURFACE, 0, 16));
        back.setContentDescription("返回");
        back.setOnClickListener(view -> finish());
        header.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView title = AppUi.text(this, "TFT 调试日志", 23, AppUi.TEXT);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setPadding(dp(14), 0, 0, 0);
        header.addView(title, new LinearLayout.LayoutParams(0, dp(52), 1));
        TextView scan = AppUi.text(this, "扫描", 13, AppUi.ACCENT);
        scan.setGravity(Gravity.CENTER);
        scan.setBackground(AppUi.shape(this, AppUi.SURFACE, AppUi.BORDER, 14));
        scan.setOnClickListener(view -> requestPermissionsThenScan());
        header.addView(scan, new LinearLayout.LayoutParams(dp(64), dp(42)));
        root.addView(header);

        status = AppUi.text(this, "扫描 TFT 调试服务", 12, AppUi.MUTED);
        status.setPadding(dp(4), dp(14), dp(4), dp(10));
        root.addView(status);
        devicesView = AppUi.column(this);
        ScrollView deviceScroll = new ScrollView(this);
        deviceScroll.addView(devicesView);
        root.addView(deviceScroll, new LinearLayout.LayoutParams(-1, dp(100)));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        action = AppUi.button(this, "停止", false);
        action.setEnabled(false);
        action.setOnClickListener(view -> stopDebug());
        actions.addView(action, new LinearLayout.LayoutParams(0, dp(48), 1));
        TextView refresh = AppUi.button(this, "重新扫描", true);
        LinearLayout.LayoutParams refreshParams = new LinearLayout.LayoutParams(0, dp(48), 1);
        refreshParams.leftMargin = dp(10);
        refresh.setOnClickListener(view -> requestPermissionsThenScan());
        actions.addView(refresh, refreshParams);
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(-1, -2);
        actionParams.topMargin = dp(10);
        root.addView(actions, actionParams);

        TextView label = AppUi.text(this, "状态快照", 12, AppUi.MUTED);
        label.setPadding(dp(4), dp(22), dp(4), dp(8));
        root.addView(label);
        snapshotView = AppUi.text(this, "未连接", 12, AppUi.TEXT);
        snapshotView.setTypeface(android.graphics.Typeface.MONOSPACE);
        snapshotView.setGravity(Gravity.TOP | Gravity.START);
        snapshotView.setPadding(dp(14), dp(14), dp(14), dp(14));
        snapshotView.setBackground(AppUi.shape(this, AppUi.SURFACE, AppUi.BORDER, 14));
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(snapshotView, new ViewGroup.LayoutParams(-1, -1));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        return root;
    }

    private void requestPermissionsThenScan() {
        if (exitAfterStop) return;
        if (Build.VERSION.SDK_INT >= 31) {
            ArrayList<String> missing = new ArrayList<>();
            if (checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED)
                missing.add(Manifest.permission.BLUETOOTH_SCAN);
            if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED)
                missing.add(Manifest.permission.BLUETOOTH_CONNECT);
            if (!missing.isEmpty()) {
                requestPermissions(missing.toArray(new String[0]), PERMISSION_REQUEST);
                return;
            }
        } else if (Build.VERSION.SDK_INT >= 23
                && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, PERMISSION_REQUEST);
            return;
        }
        startScan();
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode != PERMISSION_REQUEST) return;
        boolean granted = results.length > 0;
        for (int result : results) granted &= result == PackageManager.PERMISSION_GRANTED;
        if (granted) startScan();
        else setStatus("需要蓝牙权限才能扫描 TFT");
    }

    private void startScan() {
        BluetoothManager manager = (BluetoothManager) getSystemService(Context.BLUETOOTH_SERVICE);
        adapter = manager == null ? null : manager.getAdapter();
        if (adapter == null || !adapter.isEnabled()) { setStatus("请先打开手机蓝牙"); return; }
        scanner = adapter.getBluetoothLeScanner();
        if (scanner == null) { setStatus("手机不支持 BLE 扫描"); return; }
        stopScan();
        closeConnection();
        devices.clear();
        renderDevices();
        try {
            ScanFilter filter = new ScanFilter.Builder().setServiceUuid(ADVERTISED_SERVICE).build();
            scanner.startScan(java.util.Collections.singletonList(filter),
                    new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), scanCallback);
            scanning = true;
            main.removeCallbacks(scanDeadline);
            main.postDelayed(scanDeadline, 12_000);
            setStatus("正在扫描 TFT 专用服务…");
        } catch (SecurityException error) {
            setStatus("蓝牙扫描权限不可用");
        }
    }

    private void stopScan() {
        main.removeCallbacks(scanDeadline);
        if (!scanning || scanner == null) return;
        try { scanner.stopScan(scanCallback); } catch (SecurityException ignored) { }
        scanning = false;
        renderDevices();
    }

    private final ScanCallback scanCallback = new ScanCallback() {
        @Override public void onScanResult(int callbackType, ScanResult result) {
            main.post(() -> {
                BluetoothDevice device = result.getDevice();
                if (!scanning || device == null || devices.contains(device)) return;
                devices.add(device);
                renderDevices();
            });
        }
        @Override public void onScanFailed(int errorCode) {
            main.post(() -> {
                if (!scanning) return;
                stopScan();
                setStatus("BLE 扫描失败 · " + errorCode);
            });
        }
    };

    private void renderDevices() {
        if (devicesView == null) return;
        devicesView.removeAllViews();
        for (BluetoothDevice device : devices) {
            TextView item = AppUi.button(this, safeName(device), false);
            item.setOnClickListener(view -> connect(device));
            devicesView.addView(item, new LinearLayout.LayoutParams(-1, dp(48)));
        }
        if (!scanning && devices.isEmpty() && gatt == null) setStatus("未发现 TFT 调试服务");
    }

    private void connect(BluetoothDevice device) {
        if (exitAfterStop) return;
        stopScan();
        closeConnection();
        token = RANDOM.nextInt();
        stage = Stage.CONNECT;
        setStatus("连接 " + safeName(device) + "…");
        try {
            gatt = device.connectGatt(this, false, callbacks, BluetoothDevice.TRANSPORT_LE);
            if (gatt == null) fail("无法连接仪表");
            else armTimeout(REQUEST_TIMEOUT_MS);
        } catch (SecurityException error) { fail("连接权限不可用"); }
    }

    private final BluetoothGattCallback callbacks = new BluetoothGattCallback() {
        @Override public void onConnectionStateChange(BluetoothGatt link, int result, int state) {
            post(link, () -> {
                if (result != BluetoothGatt.GATT_SUCCESS || state == BluetoothProfile.STATE_DISCONNECTED) {
                    fail("已断开 · GATT " + result);
                } else if (state == BluetoothProfile.STATE_CONNECTED && stage == Stage.CONNECT) {
                    stage = Stage.DISCOVER;
                    setStatus("已连接 · 获取服务…");
                    if (!link.discoverServices()) fail("无法读取蓝牙服务");
                    else armTimeout(REQUEST_TIMEOUT_MS);
                }
            });
        }

        @Override public void onMtuChanged(BluetoothGatt link, int mtu, int result) {
            post(link, () -> {
                if (stage != Stage.MTU) return;
                if (result != BluetoothGatt.GATT_SUCCESS || mtu < 58) {
                    fail("MTU " + mtu + " 无法接收完整快照 · GATT " + result);
                } else {
                    stage = Stage.SUBSCRIBE;
                    subscribe(link);
                }
            });
        }

        @Override public void onServicesDiscovered(BluetoothGatt link, int result) {
            post(link, () -> {
                if (stage != Stage.DISCOVER) return;
                if (result != BluetoothGatt.GATT_SUCCESS) { fail("服务发现失败 · GATT " + result); return; }
                BluetoothGattService service = link.getService(SERVICE);
                if (service == null) { fail("未找到 TFT 调试服务"); return; }
                tx = service.getCharacteristic(WRITE);
                rx = service.getCharacteristic(NOTIFY);
                cccd = rx == null ? null : rx.getDescriptor(CCCD);
                if (tx == null || cccd == null
                        || (tx.getProperties() & BluetoothGattCharacteristic.PROPERTY_WRITE) == 0
                        || (rx.getProperties() & BluetoothGattCharacteristic.PROPERTY_NOTIFY) == 0) {
                    fail("调试服务特征不完整");
                    return;
                }
                stage = Stage.MTU;
                if (!link.requestMtu(251)) fail("无法请求调试所需的蓝牙 MTU");
                else armTimeout(REQUEST_TIMEOUT_MS);
            });
        }

        @Override public void onDescriptorWrite(BluetoothGatt link, BluetoothGattDescriptor descriptor, int result) {
            post(link, () -> {
                if (stage != Stage.SUBSCRIBE || !CCCD.equals(descriptor.getUuid())
                        || !NOTIFY.equals(descriptor.getCharacteristic().getUuid())) return;
                if (result == BluetoothGatt.GATT_SUCCESS) {
                    setStatus("已订阅 · 等待 TFT 确认调试模式");
                    send(Stage.START, TftDebugProtocol.enable(token));
                } else if (!retryAfterPairing(link, result, () -> subscribe(link))) {
                    fail("通知订阅失败 · GATT " + result);
                }
            });
        }

        @Override public void onCharacteristicWrite(BluetoothGatt link, BluetoothGattCharacteristic characteristic,
                                                     int result) {
            post(link, () -> {
                if (!WRITE.equals(characteristic.getUuid()) || !awaitingReply()) return;
                if (result != BluetoothGatt.GATT_SUCCESS) { fail("调试命令失败 · GATT " + result); return; }
                writeConfirmed = true;
                completeExchange();
            });
        }

        @Override public void onCharacteristicChanged(BluetoothGatt link, BluetoothGattCharacteristic characteristic,
                                                       byte[] value) {
            if (NOTIFY.equals(characteristic.getUuid())) post(link, () -> receive(value));
        }
        @SuppressWarnings("deprecation")
        @Override public void onCharacteristicChanged(BluetoothGatt link, BluetoothGattCharacteristic characteristic) {
            byte[] value = characteristic.getValue();
            if (value != null) onCharacteristicChanged(link, characteristic, value.clone());
        }
    };

    private void post(BluetoothGatt link, Runnable action) {
        main.post(() -> {
            if (link != gatt) return;
            try { action.run(); } catch (SecurityException error) { fail("蓝牙权限不可用"); }
        });
    }

    private void armTimeout(long milliseconds) {
        main.removeCallbacks(deadline);
        main.postDelayed(deadline, milliseconds);
    }

    private void subscribe(BluetoothGatt link) {
        if (!link.setCharacteristicNotification(rx, true)) { fail("无法启用 TFT 通知"); return; }
        byte[] value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE;
        boolean started = Build.VERSION.SDK_INT >= 33
                ? link.writeDescriptor(cccd, value) == BluetoothStatusCodes.SUCCESS
                : cccd.setValue(value) && link.writeDescriptor(cccd);
        if (!started) fail("提交通知订阅失败");
        else armTimeout(REQUEST_TIMEOUT_MS);
    }

    private boolean retryAfterPairing(BluetoothGatt link, int result, Runnable retry) {
        if (result != BluetoothGatt.GATT_INSUFFICIENT_AUTHENTICATION
                && result != BluetoothGatt.GATT_INSUFFICIENT_ENCRYPTION) return false;
        BluetoothDevice device = link.getDevice();
        if (pairingRequested || device == null) return false;
        try {
            int bond = device.getBondState();
            if (bond != BluetoothDevice.BOND_NONE && bond != BluetoothDevice.BOND_BONDING) return false;
            registerBondReceiver();
            if (bondReceiver == null) return false;
            pairingRequested = true;
            afterPairing = retry;
            if (bond == BluetoothDevice.BOND_NONE && !device.createBond()) return false;
            setStatus("请在 Android 系统配对提示中确认 TFT");
            armTimeout(25_000);
            return true;
        } catch (SecurityException error) { return false; }
    }

    private BroadcastReceiver bondReceiver;
    private void registerBondReceiver() {
        if (bondReceiver != null) return;
        bondReceiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                if (!BluetoothDevice.ACTION_BOND_STATE_CHANGED.equals(intent.getAction())) return;
                BluetoothDevice changed;
                if (Build.VERSION.SDK_INT >= 33) changed = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice.class);
                else changed = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                if (changed == null || gatt == null || !changed.equals(gatt.getDevice())) return;
                int state = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR);
                if (state == BluetoothDevice.BOND_BONDED && afterPairing != null) {
                    Runnable retry = afterPairing;
                    afterPairing = null;
                    post(gatt, retry);
                } else if (state == BluetoothDevice.BOND_NONE && afterPairing != null) {
                    fail("TFT 系统配对未完成");
                }
            }
        };
        try {
            IntentFilter filter = new IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(bondReceiver, filter, Context.RECEIVER_EXPORTED);
            else registerReceiver(bondReceiver, filter);
        } catch (RuntimeException error) { bondReceiver = null; }
    }

    private void send(Stage operation, byte[] packet) {
        BluetoothGatt link = gatt;
        if (link == null || tx == null) return;
        stage = operation;
        reply = null;
        writeConfirmed = false;
        try {
            int mode = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT;
            tx.setWriteType(mode);
            boolean started = Build.VERSION.SDK_INT >= 33
                    ? link.writeCharacteristic(tx, packet, mode) == BluetoothStatusCodes.SUCCESS
                    : tx.setValue(packet) && link.writeCharacteristic(tx);
            if (!started) fail("调试命令提交失败");
            else armTimeout(REQUEST_TIMEOUT_MS);
        } catch (SecurityException error) { fail("写入调试命令权限不可用"); }
    }

    private void receive(byte[] frame) {
        if (!awaitingReply() || reply != null) return;
        if (!isAck(frame, token, stage == Stage.SNAPSHOT ? 1 : 0)
                && (stage != Stage.SNAPSHOT || TftDebugProtocol.parse(frame, token) == null)) return;
        reply = frame;
        completeExchange();
    }

    private boolean awaitingReply() {
        return stage == Stage.START || stage == Stage.SNAPSHOT || stage == Stage.STOP;
    }

    private void completeExchange() {
        if (!writeConfirmed || reply == null) return;
        main.removeCallbacks(deadline);
        if (stage == Stage.SNAPSHOT) {
            TftDebugProtocol.Snapshot snapshot = TftDebugProtocol.parse(reply, token);
            if (snapshot == null || !snapshot.active) { fail("TFT 已退出调试模式"); return; }
            showSnapshot(snapshot);
        } else {
            if (reply[15] != 'O' || reply[16] != 'K') { fail("TFT 未确认调试命令"); return; }
            if (stage == Stage.STOP) { fail("调试已停止"); return; }
            action.setEnabled(true);
            setStatus("调试已开启");
        }
        stage = null;
        main.postDelayed(stopRequested ? stop : poll, POLL_INTERVAL_MS);
    }

    private static boolean isAck(byte[] frame, int expectedToken, int index) {
        if (frame == null || frame.length != 17 || frame[0] != 'N' || frame[1] != 'B'
                || frame[2] != 'R' || frame[3] != '1') return false;
        java.nio.ByteBuffer data = java.nio.ByteBuffer.wrap(frame).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        data.position(4);
        return data.getInt() == expectedToken && (data.get() & 255) == TftDebugProtocol.COMMAND
                && (data.get() & 255) == index && (data.get() & 255) == 6
                && frame[11] == 'D' && frame[12] == 'B' && frame[13] == 'G' && frame[14] == '1';
    }

    private void showSnapshot(TftDebugProtocol.Snapshot value) {
        StringBuilder events = new StringBuilder();
        for (int event : value.events) {
            if (events.length() > 0) events.append(' ');
            events.append(String.format(Locale.US, "%02X", event & 255));
        }
        String text = String.format(Locale.US,
                "page %d · native %d · select %d\nqueue %d · speed %s km/h · power %s W\nvoltage %s V · current %s A\ntick %d · sequence %d\nevents %s",
                value.page, value.nativePage, value.selection, value.queueDepth,
                tenths(value.speed), signed(value.power), centivolts(value.voltage), deciamps(value.current),
                value.tick, value.sequence, events.length() == 0 ? "—" : events.toString());
        runOnUiThread(() -> { if (snapshotView != null) snapshotView.setText(text); });
    }

    private boolean stopRequested;
    private boolean exitAfterStop;
    private final Runnable stop = () -> send(Stage.STOP, TftDebugProtocol.disable(token));

    private void stopDebug() {
        main.removeCallbacks(poll);
        stopRequested = true;
        action.setEnabled(false);
        if (!awaitingReply()) stop.run();
    }

    private void fail(String message) {
        closeConnection();
        setStatus(message);
        if (exitAfterStop) finishPage();
    }

    private void closeConnection() {
        main.removeCallbacks(poll);
        main.removeCallbacks(stop);
        main.removeCallbacks(deadline);
        stage = null;
        stopRequested = false;
        if (action != null) action.setEnabled(false);
        pairingRequested = false;
        afterPairing = null;
        BluetoothGatt old = gatt;
        gatt = null;
        tx = null;
        rx = null;
        cccd = null;
        if (old != null) {
            try { old.disconnect(); } catch (SecurityException ignored) { }
            try { old.close(); } catch (SecurityException ignored) { }
        }
    }

    private static String tenths(int value) { return value == 0xffff ? "--" : String.format(Locale.US, "%.1f", value / 10.0); }
    private static String signed(int value) { return value == 0xffff ? "--" : Integer.toString(value); }
    private static String centivolts(int value) { return value == 0xffff ? "--.--" : String.format(Locale.US, "%.2f", value / 100.0); }
    private static String deciamps(int value) { return value == 0xffff ? "--.-" : String.format(Locale.US, "%.1f", value / 10.0); }

    private String safeName(BluetoothDevice device) {
        try {
            String name = device.getName();
            return name == null || name.isEmpty() ? device.getAddress() : name;
        } catch (SecurityException error) { return "TFT · " + device.getAddress(); }
    }

    private void setStatus(String text) { runOnUiThread(() -> { if (status != null) status.setText(text); }); }
    private int dp(int value) { return AppUi.dp(this, value); }

    @Override public void finish() {
        if (exitAfterStop) return;
        if (gatt != null && (action.isEnabled() || stopRequested)) {
            exitAfterStop = true;
            if (!stopRequested) stopDebug();
            return;
        }
        finishPage();
    }

    private void finishPage() {
        super.finish();
        overridePendingTransition(R.anim.settings_page_back_enter, R.anim.settings_page_back_exit);
    }

    @Override protected void onDestroy() {
        stopScan();
        if (bondReceiver != null) {
            try { unregisterReceiver(bondReceiver); } catch (RuntimeException ignored) { }
            bondReceiver = null;
        }
        closeConnection();
        super.onDestroy();
    }
}

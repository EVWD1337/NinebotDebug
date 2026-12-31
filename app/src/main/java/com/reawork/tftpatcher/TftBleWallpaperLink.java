package com.reawork.tftpatcher;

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
import android.bluetooth.le.ScanRecord;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelUuid;
import android.os.SystemClock;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

final class TftBleWallpaperLink {
    interface Listener {
        void onDevice(BluetoothDevice device, int rssi);
        void onScanFinished(String error);
        void onProgress(String stage, int percent);
        void onUploadFinished(String error);
    }

    private static final UUID SERVICE = UUID.fromString("0f8e808d-ae2d-4c13-b5e2-d5d24070d021");
    private static final UUID WRITE = UUID.fromString("0f8e808d-ae2d-4c13-b5e2-d5d24070d022");
    private static final UUID NOTIFY = UUID.fromString("0f8e808d-ae2d-4c13-b5e2-d5d24070d023");
    private static final UUID CCCD = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
    private static final ParcelUuid ADVERTISED_SERVICE = new ParcelUuid(SERVICE);
    private static final long FRAME_TIMEOUT_MS = 6_000;
    private static final long PAIRING_TIMEOUT_MS = 25_000;
    private static final long BOND_REPORT_DELAY_MS = 3_000;
    private static final int DATA = 0x77;
    private static final int TOTAL_CHUNKS = (TftWallpaperProtocol.SIZE + 127) / 128;
    private static final int CONTROL = 0x8A;
    private static final byte[] CAPABILITY = bytes("NBG1?!");
    private static final byte[] CONFIRM = bytes("NBG1ON");
    private static final byte[] DENIED = bytes("NBG1NO");
    private static final byte[] WAIT = bytes("NBG1WT");
    private static final byte[] OK = bytes("NBG1OK");
    private static final SecureRandom TOKENS = new SecureRandom();

    private enum Stage { CONNECT, DISCOVER, MTU, SUBSCRIBE, UPLOAD }

    private final Activity context;
    private final Listener listener;
    private final BluetoothAdapter adapter;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final StringBuilder diagnostics = new StringBuilder();
    private BluetoothLeScanner scanner;
    private ScanCallback scanCallback;
    private Runnable scanDeadline;
    private Session session;
    private boolean closed;

    TftBleWallpaperLink(Activity context, Listener listener) {
        this.context = context;
        this.listener = listener;
        BluetoothManager manager = context.getSystemService(BluetoothManager.class);
        adapter = manager == null ? null : manager.getAdapter();
    }

    boolean hasAdapter() {
        return adapter != null;
    }

    boolean isBluetoothEnabled() {
        try {
            return adapter != null && adapter.isEnabled();
        } catch (SecurityException error) {
            return false;
        }
    }

    void scan() {
        if (closed || session != null) return;
        stopScan();
        try {
            scanner = adapter.getBluetoothLeScanner();
            if (scanner == null) {
                listener.onScanFinished("无法启动蓝牙扫描。");
                return;
            }
            scanCallback = new ScanCallback() {
                @Override
                public void onScanResult(int callbackType, ScanResult result) {
                    main.post(() -> {
                        if (scanCallback == this) observe(result);
                    });
                }

                @Override
                public void onScanFailed(int errorCode) {
                    main.post(() -> {
                        if (scanCallback != this) return;
                        stopScan();
                        listener.onScanFinished("扫描失败（蓝牙状态 " + errorCode + "）。");
                    });
                }
            };
            ScanFilter filter = new ScanFilter.Builder().setServiceUuid(ADVERTISED_SERVICE).build();
            scanner.startScan(Collections.singletonList(filter), new ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), scanCallback);
            scanDeadline = () -> {
                stopScan();
                listener.onScanFinished(null);
            };
            main.postDelayed(scanDeadline, 15_000);
        } catch (RuntimeException error) {
            stopScan();
            listener.onScanFinished("无法启动蓝牙扫描，请检查蓝牙和权限。");
        }
    }

    private void observe(ScanResult result) {
        ScanRecord advertisement = result.getScanRecord();
        if (advertisement == null || advertisement.getServiceUuids() == null
                || !advertisement.getServiceUuids().contains(ADVERTISED_SERVICE)
                || !result.isConnectable()) return;
        listener.onDevice(result.getDevice(), result.getRssi());
    }

    void stopScan() {
        if (scanDeadline != null) main.removeCallbacks(scanDeadline);
        scanDeadline = null;
        ScanCallback oldCallback = scanCallback;
        scanCallback = null;
        BluetoothLeScanner oldScanner = scanner;
        scanner = null;
        if (oldScanner != null && oldCallback != null) {
            try {
                oldScanner.stopScan(oldCallback);
            } catch (SecurityException ignored) {
                // Bluetooth permissions can be removed while the activity is open.
            }
        }
    }

    void upload(BluetoothDevice device, byte[] image) {
        if (closed || session != null) return;
        stopScan();
        Session attempt = new Session(device, image);
        session = attempt;
        diagnostics.setLength(0);
        diagnostics.append("TFT BLE wallpaper · Android ").append(Build.VERSION.SDK_INT)
                .append(" · ").append(Instant.now()).append('\n');
        attempt.bondState = readBondState(device);
        log(attempt, "连接开始 · 配对状态 " + bondLabel(attempt.bondState));
        observeBondState(attempt);
        try {
            attempt.gatt = device.connectGatt(context, false, callbacks, BluetoothDevice.TRANSPORT_LE);
            if (attempt.gatt == null) {
                finish(attempt, "无法连接仪表。");
                return;
            }
            deadline(attempt, 12_000, () -> finish(attempt, "连接仪表超时。"));
        } catch (RuntimeException error) {
            finish(attempt, "无法连接仪表，请检查蓝牙和权限。");
        }
    }

    private void discover(Session attempt) {
        attempt.stage = Stage.DISCOVER;
        log(attempt, "已连接，发现服务");
        if (!attempt.gatt.discoverServices()) {
            finish(attempt, "无法读取仪表蓝牙服务。");
            return;
        }
        deadline(attempt, 10_000, () -> finish(attempt, "读取仪表蓝牙服务超时。"));
    }

    private void services(Session attempt, int status) {
        if (status != BluetoothGatt.GATT_SUCCESS) {
            finish(attempt, "读取仪表蓝牙服务失败（GATT " + status + "）。");
            return;
        }
        BluetoothGattService service = attempt.gatt.getService(SERVICE);
        if (service != null) {
            attempt.writer = service.getCharacteristic(WRITE);
            attempt.receiver = service.getCharacteristic(NOTIFY);
        }
        if (!supports(attempt.writer, BluetoothGattCharacteristic.PROPERTY_WRITE)
                || !supports(attempt.receiver, BluetoothGattCharacteristic.PROPERTY_NOTIFY)) {
            finish(attempt, "此设备未提供独立 TFT 换图服务。");
            return;
        }
        attempt.stage = Stage.MTU;
        log(attempt, "已匹配 TFT 换图服务");
        if (!attempt.gatt.requestMtu(251)) {
            finish(attempt, "无法协商换图所需的蓝牙 MTU。");
            return;
        }
        deadline(attempt, 6_000, () -> finish(attempt, "蓝牙 MTU 协商超时。"));
    }

    private static boolean supports(BluetoothGattCharacteristic characteristic, int property) {
        return characteristic != null && (characteristic.getProperties() & property) != 0;
    }

    private void subscribe(Session attempt, int mtu, int status) {
        log(attempt, "MTU " + mtu + " · GATT " + status);
        if (status != BluetoothGatt.GATT_SUCCESS || mtu < TftBleWallpaperFrames.MIN_MTU) {
            finish(attempt, "当前蓝牙 MTU 无法传输图片（至少 "
                    + TftBleWallpaperFrames.MIN_MTU + "）。");
            return;
        }
        BluetoothGattDescriptor descriptor = attempt.receiver.getDescriptor(CCCD);
        if (descriptor == null || !attempt.gatt.setCharacteristicNotification(attempt.receiver, true)) {
            finish(attempt, "无法启用仪表蓝牙回执。");
            return;
        }
        attempt.stage = Stage.SUBSCRIBE;
        subscribeDescriptor(attempt, descriptor);
    }

    private void subscribeDescriptor(Session attempt, BluetoothGattDescriptor descriptor) {
        if (!writeDescriptor(attempt.gatt, descriptor)) {
            finish(attempt, "仪表未接受蓝牙订阅。");
            return;
        }
        deadline(attempt, 6_000, () -> finish(attempt, "等待仪表确认蓝牙订阅超时。"));
    }

    @SuppressWarnings("deprecation")
    private static boolean writeDescriptor(BluetoothGatt gatt, BluetoothGattDescriptor descriptor) {
        byte[] value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE;
        if (Build.VERSION.SDK_INT >= 33) {
            return gatt.writeDescriptor(descriptor, value) == BluetoothStatusCodes.SUCCESS;
        }
        return descriptor.setValue(value) && gatt.writeDescriptor(descriptor);
    }

    private void startTransfer(Session attempt) {
        clearDeadline(attempt);
        attempt.stage = Stage.UPLOAD;
        log(attempt, "TFT 确认订阅，开始壁纸协议");
        new Thread(() -> {
            String failure = null;
            try {
                TftWallpaperProtocol.upload(new DirectTransport(attempt), attempt.image);
            } catch (Exception error) {
                Throwable cause = error.getCause();
                failure = cause instanceof IOException ? cause.getMessage() : error.getMessage();
                if (failure == null || failure.isEmpty()) failure = "蓝牙换图失败。";
            }
            String result = failure;
            main.post(() -> finish(attempt, result));
        }, "tft-ble-wallpaper-transfer").start();
    }

    private void submit(Session attempt, Exchange exchange) {
        if (session != attempt || attempt.ended) {
            exchange.future.completeExceptionally(new IOException("仪表蓝牙连接已结束。"));
            return;
        }
        if (attempt.exchange != null) {
            finish(attempt, "仪表仍在处理上一条换图指令。");
            exchange.future.completeExceptionally(new IOException("换图请求发生重叠。"));
            return;
        }
        attempt.exchange = exchange;
        sendExchange(attempt, exchange);
    }

    private void sendExchange(Session attempt, Exchange exchange) {
        try {
            if (!writeFrame(attempt, exchange.frame)) {
                finish(attempt, "Android 未能发送换图指令。");
                return;
            }
            deadline(attempt, FRAME_TIMEOUT_MS, () -> {
                if (exchange.confirm && !attempt.committed) {
                    finish(attempt, "未收到仪表保存确认，请检查 TFT 首页。");
                } else if (!exchange.attWriteConfirmed) {
                    finish(attempt, "等待仪表写入响应超时。");
                } else if (exchange.capability) {
                    finish(attempt, "仪表未确认蓝牙换图，请打开仪表「蓝牙换图」并确认已写入配套 TFT 固件。");
                } else {
                    finish(attempt, "等待仪表换图回执超时。");
                }
            });
        } catch (RuntimeException error) {
            finish(attempt, "蓝牙写入中断。");
        }
    }

    @SuppressWarnings("deprecation")
    private static boolean writeFrame(Session attempt, byte[] frame) {
        int writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT;
        if (Build.VERSION.SDK_INT >= 33) {
            return attempt.gatt.writeCharacteristic(attempt.writer, frame, writeType)
                    == BluetoothStatusCodes.SUCCESS;
        }
        attempt.writer.setWriteType(writeType);
        return attempt.writer.setValue(frame) && attempt.gatt.writeCharacteristic(attempt.writer);
    }

    private void completeExchange(Session attempt, Exchange exchange) {
        if (!exchange.attWriteConfirmed || exchange.reply == null) return;
        clearDeadline(attempt);
        attempt.exchange = null;
        exchange.future.complete(exchange.reply);
    }

    private boolean retryAfterPairing(Session attempt, int status, Runnable retry) {
        if (status != BluetoothGatt.GATT_INSUFFICIENT_AUTHENTICATION
                && status != BluetoothGatt.GATT_INSUFFICIENT_ENCRYPTION) return false;
        if (attempt.pairingRequested || attempt.bondReceiver == null) return false;
        int bondState = readBondState(attempt.device);
        updateBondState(attempt, attempt.bondState, bondState);
        if (bondState == BluetoothDevice.BOND_NONE) {
            if (!attempt.device.createBond()) return false;
        } else if (bondState != BluetoothDevice.BOND_BONDING) {
            return false;
        }
        attempt.pairingRequested = true;
        attempt.afterPairing = retry;
        log(attempt, "仪表要求系统配对 · GATT " + status);
        listener.onProgress("请在 Android 系统提示中完成仪表配对。", -1);
        deadline(attempt, PAIRING_TIMEOUT_MS, () -> finish(attempt, "等待仪表配对超时。"));
        return true;
    }

    private final BluetoothGattCallback callbacks = new BluetoothGattCallback() {
        @Override
        public void onConnectionStateChange(BluetoothGatt gatt, int status, int state) {
            post(gatt, attempt -> {
                if (status != BluetoothGatt.GATT_SUCCESS || state == BluetoothProfile.STATE_DISCONNECTED) {
                    String error = "仪表蓝牙已断开（GATT " + status + "）。";
                    if (attempt.exchange != null && attempt.exchange.confirm) {
                        error += " 请检查 TFT 首页是否已换图。";
                    }
                    log(attempt, "连接结束 · GATT " + status + " · " + attempt.stage);
                    finish(attempt, error, true);
                } else if (state == BluetoothProfile.STATE_CONNECTED && attempt.stage == Stage.CONNECT) {
                    discover(attempt);
                }
            });
        }

        @Override
        public void onServicesDiscovered(BluetoothGatt gatt, int status) {
            post(gatt, attempt -> {
                if (attempt.stage == Stage.DISCOVER) services(attempt, status);
            });
        }

        @Override
        public void onMtuChanged(BluetoothGatt gatt, int mtu, int status) {
            post(gatt, attempt -> {
                if (attempt.stage == Stage.MTU) subscribe(attempt, mtu, status);
            });
        }

        @Override
        public void onDescriptorWrite(BluetoothGatt gatt, BluetoothGattDescriptor descriptor, int status) {
            post(gatt, attempt -> {
                if (attempt.stage != Stage.SUBSCRIBE || !CCCD.equals(descriptor.getUuid())
                        || !NOTIFY.equals(descriptor.getCharacteristic().getUuid())) return;
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    startTransfer(attempt);
                } else if (!retryAfterPairing(attempt, status, () -> subscribeDescriptor(attempt, descriptor))) {
                    finish(attempt, "仪表蓝牙订阅失败（GATT " + status + "）。");
                }
            });
        }

        @Override
        public void onCharacteristicWrite(BluetoothGatt gatt, BluetoothGattCharacteristic ch, int status) {
            if (!WRITE.equals(ch.getUuid())) return;
            post(gatt, attempt -> {
                Exchange exchange = attempt.exchange;
                if (exchange == null || exchange.attWriteConfirmed) return;
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    if (exchange.reply == null
                            && retryAfterPairing(attempt, status, () -> sendExchange(attempt, exchange))) return;
                    finish(attempt, "仪表写入失败（GATT " + status + "）。");
                    return;
                }
                exchange.attWriteConfirmed = true;
                completeExchange(attempt, exchange);
            });
        }

        private void notification(BluetoothGatt gatt, UUID uuid, byte[] value) {
            if (!NOTIFY.equals(uuid) || value == null) return;
            byte[] frame = value.clone();
            post(gatt, attempt -> {
                Exchange exchange = attempt.exchange;
                if (exchange == null || exchange.reply != null) return;
                exchange.reply = TftBleWallpaperFrames.reply(frame, attempt.token,
                        exchange.command, exchange.index, exchange.responseLength);
                if (exchange.reply == null) return;
                if (exchange.confirm && Arrays.equals(exchange.reply, OK)) {
                    attempt.committed = true;
                    log(attempt, "TFT 已确认保存");
                }
                if (exchange.capability) {
                    log(attempt, Arrays.equals(exchange.reply, OK) ? "TFT 已允许换图"
                            : "TFT 未允许换图");
                }
                if (exchange.command == CONTROL && Arrays.equals(exchange.reply, WAIT) && !attempt.waitingForTft) {
                    log(attempt, "TFT 正在准备换图");
                    attempt.waitingForTft = true;
                }
                if (exchange.command == DATA) recordDataReceipt(attempt, exchange);
                completeExchange(attempt, exchange);
            });
        }

        @Override
        public void onCharacteristicChanged(BluetoothGatt gatt, BluetoothGattCharacteristic ch, byte[] value) {
            notification(gatt, ch.getUuid(), value);
        }

        @Override
        @SuppressWarnings("deprecation")
        public void onCharacteristicChanged(BluetoothGatt gatt, BluetoothGattCharacteristic ch) {
            if (Build.VERSION.SDK_INT < 33) notification(gatt, ch.getUuid(), ch.getValue());
        }
    };

    private interface GattStep {
        void apply(Session attempt);
    }

    private void post(BluetoothGatt gatt, GattStep step) {
        main.post(() -> {
            Session attempt = session;
            if (attempt == null || attempt.ended || attempt.gatt != gatt) return;
            try {
                step.apply(attempt);
            } catch (RuntimeException error) {
                finish(attempt, "蓝牙操作中断。");
            }
        });
    }

    private void deadline(Session attempt, long millis, Runnable action) {
        clearDeadline(attempt);
        attempt.deadline = action;
        main.postDelayed(action, millis);
    }

    private void clearDeadline(Session attempt) {
        if (attempt.deadline != null) main.removeCallbacks(attempt.deadline);
        attempt.deadline = null;
    }

    private void finish(Session attempt, String error) {
        finish(attempt, error, false);
    }

    private void finish(Session attempt, String error, boolean observeAfterDisconnect) {
        if (session != attempt || attempt.ended) return;
        attempt.ended = true;
        attempt.endedAt = SystemClock.elapsedRealtime();
        attempt.endError = attempt.committed ? null : error;
        attempt.afterPairing = null;
        clearDeadline(attempt);
        if (attempt.exchange != null) {
            Exchange pending = attempt.exchange;
            log(attempt, "结束时等待命令 0x" + Integer.toHexString(pending.command)
                    + " · 索引 " + pending.index + " · ATT 写入确认 " + pending.attWriteConfirmed
                    + " · TFT 回执 " + (pending.reply != null));
            pending.future.completeExceptionally(new IOException(
                    error != null ? error : "仪表蓝牙连接已结束。"));
            attempt.exchange = null;
        }
        if (attempt.gatt != null) {
            try {
                attempt.gatt.disconnect();
            } catch (SecurityException ignored) {
                // Bluetooth permissions may have changed during transfer.
            }
            try {
                attempt.gatt.close();
            } catch (SecurityException ignored) {
                // Ended sessions ignore any late GATT callbacks.
            }
        }
        if (!closed && !attempt.committed && observeAfterDisconnect) {
            listener.onProgress("连接已断开，正在确认配对状态…", -1);
            deadline(attempt, BOND_REPORT_DELAY_MS, () -> completeFinish(attempt));
        } else {
            completeFinish(attempt);
        }
    }

    private void completeFinish(Session attempt) {
        if (session != attempt) return;
        session = null;
        clearDeadline(attempt);
        updateBondState(attempt, attempt.bondState, readBondState(attempt.device));
        if (attempt.bondReceiver != null) context.unregisterReceiver(attempt.bondReceiver);
        String summary = transferSummary(attempt);
        log(attempt, summary + " · 配对状态 " + bondLabel(attempt.bondState));
        String error = attempt.endError;
        if (error != null) {
            log(attempt, error);
            String detail = attempt.bondFailed
                    ? "检测到仪表配对未完成。"
                    : "仪表配对状态：" + bondLabel(attempt.bondState) + "。";
            error += "\n" + detail + "\n" + summary;
        }
        if (!closed) listener.onUploadFinished(error);
    }

    void close() {
        closed = true;
        stopScan();
        if (session == null) return;
        if (session.ended) completeFinish(session);
        else finish(session, "已退出蓝牙换图。");
    }

    String diagnosticLog() {
        return diagnostics.toString();
    }

    private void recordDataReceipt(Session attempt, Exchange exchange) {
        if (exchange.responseLength == 4) {
            byte[] reply = exchange.reply;
            int sequence = (reply[0] & 255) | ((reply[1] & 255) << 8)
                    | ((reply[2] & 255) << 16) | (reply[3] << 24);
            if (sequence != attempt.confirmedChunks) {
                log(attempt, "TFT 窗口序号 " + sequence + "，预期 " + attempt.confirmedChunks);
                return;
            }
        }
        attempt.confirmedChunks++;
        attempt.confirmedBytes += exchange.dataLength;
        if (attempt.confirmedChunks == 1 || attempt.confirmedChunks % 16 == 0
                || attempt.confirmedChunks == TOTAL_CHUNKS || exchange.responseLength == 4) {
            log(attempt, transferSummary(attempt));
        }
    }

    private String transferSummary(Session attempt) {
        long now = attempt.ended ? attempt.endedAt : SystemClock.elapsedRealtime();
        long millis = now - attempt.startedAt;
        int percent = attempt.confirmedBytes * 100 / TftWallpaperProtocol.SIZE;
        return "已确认 " + attempt.confirmedChunks + "/" + TOTAL_CHUNKS + " 块（" + percent
                + "%） · 用时 " + millis + " ms";
    }

    private void log(Session attempt, String event) {
        diagnostics.append('+').append(SystemClock.elapsedRealtime() - attempt.startedAt)
                .append(" ms · ").append(event).append('\n');
    }

    private void observeBondState(Session attempt) {
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ignored, Intent intent) {
                if (session != attempt || !BluetoothDevice.ACTION_BOND_STATE_CHANGED.equals(intent.getAction())
                        || !attempt.device.equals(bondDevice(intent))) return;
                int previous = intent.getIntExtra(BluetoothDevice.EXTRA_PREVIOUS_BOND_STATE, BluetoothDevice.ERROR);
                int current = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR);
                updateBondState(attempt, previous, current);
                if (attempt.ended || attempt.afterPairing == null) return;
                if (current == BluetoothDevice.BOND_BONDED) {
                    Runnable retry = attempt.afterPairing;
                    attempt.afterPairing = null;
                    post(attempt.gatt, active -> retry.run());
                } else if (current == BluetoothDevice.BOND_NONE) {
                    finish(attempt, "仪表配对未完成。");
                }
            }
        };
        IntentFilter filter = new IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                context.registerReceiver(receiver, filter);
            }
            attempt.bondReceiver = receiver;
        } catch (RuntimeException error) {
            log(attempt, "系统配对状态监听不可用");
        }
    }

    @SuppressWarnings("deprecation")
    private static BluetoothDevice bondDevice(Intent intent) {
        if (Build.VERSION.SDK_INT >= 33) {
            return intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice.class);
        }
        return intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
    }

    private void updateBondState(Session attempt, int previous, int current) {
        if (current == BluetoothDevice.ERROR) return;
        if (previous != current || attempt.bondState != current) {
            log(attempt, "仪表配对：" + bondLabel(previous) + " → " + bondLabel(current));
        }
        if (current == BluetoothDevice.BOND_NONE && (previous == BluetoothDevice.BOND_BONDING
                || attempt.bondState == BluetoothDevice.BOND_BONDING)) {
            attempt.bondFailed = true;
        } else if (current == BluetoothDevice.BOND_BONDED || current == BluetoothDevice.BOND_BONDING) {
            attempt.bondFailed = false;
        }
        attempt.bondState = current;
    }

    private static int readBondState(BluetoothDevice device) {
        try {
            return device.getBondState();
        } catch (SecurityException error) {
            return BluetoothDevice.ERROR;
        }
    }

    private static String bondLabel(int state) {
        switch (state) {
            case BluetoothDevice.BOND_NONE: return "未配对";
            case BluetoothDevice.BOND_BONDING: return "配对中";
            case BluetoothDevice.BOND_BONDED: return "已配对";
            default: return "未知";
        }
    }

    private final class DirectTransport implements TftWallpaperProtocol.Transport {
        private final Session attempt;

        DirectTransport(Session attempt) {
            this.attempt = attempt;
        }

        @Override
        public void progress(String stage, int percent) {
            main.post(() -> {
                if (session == attempt && !attempt.ended) listener.onProgress(stage, percent);
            });
        }

        @Override
        public byte[] request(int command, int index, byte[] data, int responseLength) throws Exception {
            Exchange exchange = new Exchange(attempt.token, command, index, data, responseLength);
            main.post(() -> submit(attempt, exchange));
            byte[] reply;
            try {
                long maxWait = FRAME_TIMEOUT_MS * 2 + PAIRING_TIMEOUT_MS + 2_000;
                reply = exchange.future.get(maxWait, TimeUnit.MILLISECONDS);
            } catch (ExecutionException error) {
                throw new IOException(error.getCause().getMessage(), error);
            }
            if (exchange.capability && Arrays.equals(reply, DENIED)) {
                throw new IOException("仪表尚未开放换图或有任务在进行。请在仪表打开「设置 → 蓝牙换图」后重试。");
            }
            return reply;
        }

        @Override
        public void pause(int millis) throws InterruptedException {
            Thread.sleep(millis);
        }
    }

    private static final class Session {
        final byte[] token = new byte[Integer.BYTES];
        final BluetoothDevice device;
        final byte[] image;
        final long startedAt = SystemClock.elapsedRealtime();
        Stage stage = Stage.CONNECT;
        BluetoothGatt gatt;
        BluetoothGattCharacteristic writer;
        BluetoothGattCharacteristic receiver;
        Runnable deadline;
        Exchange exchange;
        boolean committed;
        boolean waitingForTft;
        BroadcastReceiver bondReceiver;
        Runnable afterPairing;
        boolean pairingRequested;
        int bondState;
        boolean bondFailed;
        int confirmedChunks;
        int confirmedBytes;
        boolean ended;
        long endedAt;
        String endError;

        Session(BluetoothDevice device, byte[] image) {
            TOKENS.nextBytes(token);
            this.device = device;
            this.image = image;
        }
    }

    private static final class Exchange {
        final CompletableFuture<byte[]> future = new CompletableFuture<>();
        final byte[] frame;
        final int command;
        final int index;
        final int responseLength;
        final int dataLength;
        final boolean capability;
        final boolean confirm;
        boolean attWriteConfirmed;
        byte[] reply;

        Exchange(byte[] token, int command, int index, byte[] data, int responseLength) {
            frame = TftBleWallpaperFrames.request(token, command, index, data);
            this.command = command;
            this.index = index;
            this.responseLength = responseLength;
            dataLength = data.length;
            capability = command == CONTROL && Arrays.equals(data, CAPABILITY);
            confirm = command == CONTROL && Arrays.equals(data, CONFIRM);
        }
    }

    private static byte[] bytes(String value) {
        return value.getBytes(StandardCharsets.US_ASCII);
    }
}

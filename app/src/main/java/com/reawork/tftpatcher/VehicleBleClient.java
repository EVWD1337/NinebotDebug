package com.reawork.tftpatcher;

import android.Manifest;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BiConsumer;

final class VehicleBleClient {
    interface DisOtaListener {
        void onStage(String message);

        void onProgress(int percent, int packetIndex, int packetCount);
    }

    interface TftOtaListener {
        void onStage(String message);

        void onProgress(int percent, int packetIndex, int packetCount);
    }

    private static final int DIS_BOARD_ID = 0x01;
    private static final int TFT_BOARD_ID = 0x23;
    private static final int PROTOCOL2_BT_ID = 0x3E;
    private static final int CMD_IAP_BEGIN = 7;
    private static final int CMD_IAP_WRITE = 8;
    private static final int CMD_IAP_CRC = 9;
    private static final int CMD_IAP_RESET = 10;
    private static final int CMD_READ = 1;
    private static final int CMD_WRITE = 2;
    private static final int CMD_WRITE_NR = 3;
    private static final int CMD_READ_ACK = 4;
    private static final int CMD_WRITE_ACK = 5;
    private static final int MZ3_SPEED_TOGGLE_REG = 0xFE;
    private static final int MZ3_SPEED_UNLOCK_MAGIC = 0x5A01;
    private static final int MZ3_SPEED_LOCK_MAGIC = 0x5A00;
    private static final int TFT_WIFI_SSID_REG = 0xE3;
    private static final int TFT_WIFI_PASS_REG = 0xEB;
    private static final int TFT_WIFI_IP_REG = 0xEF;
    private static final int DIS_HANDLE_RGB1_INDEX = 142;
    private static final int DIS_HANDLE_RGB2_INDEX = 157;
    private static final int TFT_IAP_LENGTH = 128;
    private static final int TFT_SMALL_PACKET_INTERVAL_MS = 10;
    private static final long DIS_PROGRESS_MIN_INTERVAL_MS = 120;
    private static final long OTA_PRIORITY_SETTLE_MS = 120;
    private static final int DIS_BEGIN_TIMEOUT_MS = 3000;
    private static final int DIS_WRITE_TIMEOUT_MS = 5000;
    private static final int DIS_CRC_TIMEOUT_MS = 5000;
    private static final int DIS_IAP_MAX_ATTEMPTS = 5;
    private static final long DIS_IAP_RETRY_DELAY_MS = 120;
    private static final int TFT_BEGIN_TIMEOUT_MS = 5000;
    private static final int TFT_WRITE_TIMEOUT_MS = 5000;
    private static final int TFT_CRC_TIMEOUT_MS = 5000;
    private static final long IAP_GATT_CALLBACK_WAIT_MS = 250;
    private static final long IAP_RESET_SETTLE_MS = 1500;
    private static final long HANDLE_RGB_WRITE_INTERVAL_MS = 120;

    interface Listener {
        void onStatus(String message);

        void onLog(String message);

        void onIdentity(Identity identity);

        void onAuthenticated();

        void onDisconnected(String reason);
    }

    private static final UUID SERVICE_NORDIC = UUID.fromString(
            "6e400001-b5a3-f393-e0a9-e50e24dcca9e"
    );
    private static final UUID TX_NORDIC = UUID.fromString(
            "6e400002-b5a3-f393-e0a9-e50e24dcca9e"
    );
    private static final UUID RX_NORDIC = UUID.fromString(
            "6e400003-b5a3-f393-e0a9-e50e24dcca9e"
    );
    private static final UUID SERVICE_NINEBOT = UUID.fromString(
            "6e400001-0000-0000-006e-696e65626f74"
    );
    private static final UUID TX_NINEBOT = UUID.fromString(
            "6e400002-0000-0000-006e-696e65626f74"
    );
    private static final UUID RX_NINEBOT = UUID.fromString(
            "6e400003-0000-0000-006e-696e65626f74"
    );
    private static final UUID CCCD = UUID.fromString(
            "00002902-0000-1000-8000-00805f9b34fb"
    );

    private final Context context;
    private final Listener listener;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
    private final EncryptedNotificationBuffer receiveBuffer = new EncryptedNotificationBuffer();
    private final Object writeLock = new Object();

    private volatile BluetoothGatt gatt;
    private BluetoothGattCharacteristic tx;
    private BluetoothGattCharacteristic rx;
    private NinebotEncryption2 encryption;
    private volatile int counter = 2;
    private volatile int highestReceived = -1;
    private volatile Pending pending;
    private volatile boolean authenticated;
    private volatile boolean writeInProgress;
    private volatile boolean assumeNoResponseCallbacksMissing;
    private volatile int negotiatedMtu = 23;
    private String deviceName;
    private byte[] authParameter;
    private byte[] serialBytes;
    private String serial;
    private boolean savedKey;
    private volatile boolean otaInProgress;

    VehicleBleClient(Context context, Listener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
    }

    synchronized void connect(BluetoothDevice device, String advertisedName) {
        disconnect("正在重新建立车辆连接", new IllegalStateException("Bluetooth connection replaced"), false);
        receiveBuffer.reset();
        counter = 2;
        highestReceived = -1;
        authenticated = false;
        writeInProgress = false;
        assumeNoResponseCallbacksMissing = false;
        try {
            deviceName = advertisedName;
            if (deviceName == null || deviceName.isEmpty()) {
                deviceName = device.getName();
            }
            if (deviceName == null || deviceName.isEmpty()) {
                fail("蓝牙广播名称不可用，无法派生 Encryption2 初始密钥");
                return;
            }
            listener.onLog(
                    "selected_device_name=" + VehicleModelCatalog.visibleDeviceName(deviceName)
                            + " address=" + maskAddress(device.getAddress())
            );
            listener.onStatus("正在建立 GATT 连接…");
            if (Build.VERSION.SDK_INT >= 23) {
                gatt = device.connectGatt(
                        context,
                        false,
                        gattCallback,
                        BluetoothDevice.TRANSPORT_LE
                );
            } else {
                gatt = device.connectGatt(context, false, gattCallback);
            }
        } catch (SecurityException error) {
            handlePermissionRevoked(error);
        }
    }

    boolean isAuthenticated() {
        return authenticated;
    }

    boolean isOtaInProgress() {
        return otaInProgress;
    }

    CompletableFuture<Void> setHandleRgbColors(byte[] rgb1, byte[] rgb2) {
        if (!authenticated) {
            return failedVoid("车辆尚未完成 Encryption2 认证");
        }
        if (otaInProgress) {
            return failedVoid("已有 OTA 或诊断操作正在执行");
        }
        if (rgb1 == null || rgb2 == null || rgb1.length != 4 || rgb2.length != 4) {
            return failedVoid("灯条颜色必须为 4 字节 RGBA/RGBW 数据");
        }
        if (pending != null) {
            return failedVoid("上一条 BLE 请求尚未完成");
        }

        otaInProgress = true;
        byte[] first = rgb1.clone();
        byte[] second = rgb2.clone();
        CompletableFuture<Void> result = new CompletableFuture<>();
        Thread thread = new Thread(() -> {
            try {
                sendEncryptedNoWait(
                        buildBoardPlainFrame(
                                DIS_BOARD_ID,
                                CMD_WRITE_NR,
                                DIS_HANDLE_RGB1_INDEX,
                                first
                        ),
                        IAP_GATT_CALLBACK_WAIT_MS
                );
                Thread.sleep(HANDLE_RGB_WRITE_INTERVAL_MS);
                sendEncryptedNoWait(
                        buildBoardPlainFrame(
                                DIS_BOARD_ID,
                                CMD_WRITE_NR,
                                DIS_HANDLE_RGB2_INDEX,
                                second
                        ),
                        IAP_GATT_CALLBACK_WAIT_MS
                );
                result.complete(null);
            } catch (Throwable error) {
                result.completeExceptionally(error);
            } finally {
                otaInProgress = false;
            }
        }, "mzmix-dis-handle-rgb");
        thread.setDaemon(true);
        thread.start();
        return result;
    }

    CompletableFuture<LightingProtocol.Settings> readLighting() {
        return exchangeLighting(null);
    }

    CompletableFuture<LightingProtocol.Settings> setLighting(LightingProtocol.State setting) {
        if (setting == null) {
            CompletableFuture<LightingProtocol.Settings> result = new CompletableFuture<>();
            result.completeExceptionally(new IllegalArgumentException("灯效设置不能为空"));
            return result;
        }
        return exchangeLighting(setting);
    }

    CompletableFuture<LightingProtocol.Settings> resetLighting(int zone) {
        return setLighting(LightingProtocol.defaultState(zone));
    }

    CompletableFuture<ThrottleLightingProtocol.Settings> readThrottleFlash() {
        return exchangeThrottleFlash(null);
    }

    CompletableFuture<ThrottleLightingProtocol.Settings> setThrottleFlash(
            ThrottleLightingProtocol.Settings setting) {
        if (setting == null) {
            CompletableFuture<ThrottleLightingProtocol.Settings> result = new CompletableFuture<>();
            result.completeExceptionally(new IllegalArgumentException("油门爆闪设置不能为空"));
            return result;
        }
        return exchangeThrottleFlash(setting);
    }

    CompletableFuture<ThrottleLightingProtocol.Inputs> readThrottleInputs() {
        CompletableFuture<ThrottleLightingProtocol.Inputs> result = new CompletableFuture<>();
        if (!authenticated || otaInProgress || pending != null) {
            result.completeExceptionally(new IllegalStateException(!authenticated
                    ? "车辆尚未完成 Encryption2 认证" : "已有固件或诊断操作正在执行"));
            return result;
        }
        otaInProgress = true;
        Pending request;
        try {
            request = newPending(ThrottleLightingProtocol::isInputsReply, 5000, false);
        } catch (Throwable error) {
            otaInProgress = false;
            result.completeExceptionally(error);
            return result;
        }
        Thread thread = new Thread(() -> {
            try {
                sendEncryptedRequest(ThrottleLightingProtocol.readInputsRequest(), request);
                ThrottleLightingProtocol.Inputs inputs = ThrottleLightingProtocol.readInputs(request.future.get());
                otaInProgress = false;
                result.complete(inputs);
            } catch (Throwable error) {
                completeExceptionally(request, error);
                otaInProgress = false;
                result.completeExceptionally(error);
            }
        }, "dis-throttle-inputs");
        thread.setDaemon(true);
        thread.start();
        return result;
    }

    CompletableFuture<PowerDiagnosticProtocol.Sample> readPowerDiagnostic() {
        CompletableFuture<PowerDiagnosticProtocol.Sample> result = new CompletableFuture<>();
        if (!authenticated || otaInProgress || pending != null) {
            result.completeExceptionally(new IllegalStateException(!authenticated
                    ? "车辆尚未完成 Encryption2 认证" : "已有固件或诊断操作正在执行"));
            return result;
        }
        otaInProgress = true;
        Pending request;
        try {
            request = newPending(PowerDiagnosticProtocol::isReply, 2000, false);
        } catch (Throwable error) {
            otaInProgress = false;
            result.completeExceptionally(error);
            return result;
        }
        Thread thread = new Thread(() -> {
            try {
                sendEncryptedRequest(PowerDiagnosticProtocol.readRequest(), request);
                PowerDiagnosticProtocol.Sample sample = PowerDiagnosticProtocol.parseReply(request.future.get());
                releaseRequestBusy(request);
                result.complete(sample);
            } catch (Throwable error) {
                completeExceptionally(request, error);
                releaseRequestBusy(request);
                result.completeExceptionally(error);
            }
        }, "dis-power-diagnostic");
        thread.setDaemon(true);
        thread.start();
        return result;
    }

    CompletableFuture<ThrottleLightingProtocol.Settings> resetThrottleFlash() {
        return exchangeThrottleFlash(ThrottleLightingProtocol.defaults());
    }

    CompletableFuture<PowerPeakProtocol.Snapshot> readPowerPeak() {
        return exchangePowerPeak(null, false);
    }

    CompletableFuture<PowerPeakProtocol.Snapshot> setPowerPeak(PowerPeakProtocol.Settings value) {
        if (value == null) {
            CompletableFuture<PowerPeakProtocol.Snapshot> failure = new CompletableFuture<>();
            failure.completeExceptionally(new IllegalArgumentException("功率爆闪设置不能为空"));
            return failure;
        }
        return exchangePowerPeak(value, false);
    }

    CompletableFuture<PowerPeakProtocol.Snapshot> clearPowerPeak() {
        return exchangePowerPeak(null, true);
    }

    CompletableFuture<Boolean> readDisplayCap() {
        return exchangeDisplayCap(null);
    }

    CompletableFuture<Boolean> setDisplayCap(boolean enabled) {
        return exchangeDisplayCap(enabled);
    }

    private synchronized CompletableFuture<Boolean> exchangeDisplayCap(Boolean enabled) {
        CompletableFuture<Boolean> result = new CompletableFuture<>();
        if (!authenticated || otaInProgress || pending != null) {
            result.completeExceptionally(new IllegalStateException(!authenticated
                    ? "请先完成车辆认证" : "请等待当前操作完成"));
            return result;
        }
        otaInProgress = true;
        Pending firstRequest;
        try {
            firstRequest = newPending(DisplayCapProtocol::isReply, 2000, false, false);
        } catch (Throwable error) {
            otaInProgress = false;
            result.completeExceptionally(error);
            return result;
        }
        Thread thread = new Thread(() -> {
            Pending request = firstRequest;
            try {
                sendEncryptedRequest(enabled == null ? DisplayCapProtocol.readRequest()
                        : DisplayCapProtocol.setRequest(enabled), request);
                boolean actual = DisplayCapProtocol.readEnabled(request.future.get());
                if (enabled != null) {
                    if (actual != enabled) throw new IllegalStateException("仪表显示修复写入未确认");
                    // Read independently after the write ACK before updating the visible state.
                    synchronized (VehicleBleClient.this) {
                        if (!authenticated || gatt != firstRequest.connection) {
                            throw new IllegalStateException("蓝牙连接已改变，请重新读取");
                        }
                        request = newPending(DisplayCapProtocol::isReply, 2000, false, false);
                    }
                    sendEncryptedRequest(DisplayCapProtocol.readRequest(), request);
                    actual = DisplayCapProtocol.readEnabled(request.future.get());
                    if (actual != enabled) throw new IllegalStateException("仪表显示修复读取与写入不一致");
                }
                releaseRequestBusy(request);
                result.complete(actual);
            } catch (Throwable error) {
                completeExceptionally(request, error);
                releaseRequestBusy(request);
                result.completeExceptionally(error);
            }
        }, "dis-display-cap");
        thread.setDaemon(true);
        thread.start();
        return result;
    }

    private CompletableFuture<PowerPeakProtocol.Snapshot> exchangePowerPeak(
            PowerPeakProtocol.Settings settings, boolean clearPeak) {
        CompletableFuture<PowerPeakProtocol.Snapshot> result = new CompletableFuture<>();
        if (!authenticated || otaInProgress || pending != null) {
            result.completeExceptionally(new IllegalStateException(!authenticated
                    ? "车辆尚未完成 Encryption2 认证" : "已有固件或诊断操作正在执行"));
            return result;
        }
        otaInProgress = true;
        Pending request;
        try {
            request = newPending(PowerPeakProtocol::isReply, 2000, false);
        } catch (Throwable error) {
            otaInProgress = false;
            result.completeExceptionally(error);
            return result;
        }
        Thread thread = new Thread(() -> {
            try {
                sendEncryptedRequest(clearPeak ? PowerPeakProtocol.clearPeakRequest()
                        : settings == null ? PowerPeakProtocol.readRequest() : PowerPeakProtocol.setRequest(settings), request);
                PowerPeakProtocol.Snapshot reply = PowerPeakProtocol.parseReply(request.future.get());
                if (settings != null && !settings.sameSetting(reply.settings)) {
                    throw new IllegalStateException("功率爆闪设置回执与请求不一致");
                }
                if (clearPeak && (reply.flags != 0 || reply.raw != 0 || reply.peak != 0 || reply.tick != 0)) {
                    throw new IllegalStateException("峰值清除回执未确认清空学习状态");
                }
                releaseRequestBusy(request);
                result.complete(reply);
            } catch (Throwable error) {
                completeExceptionally(request, error);
                releaseRequestBusy(request);
                result.completeExceptionally(error);
            }
        }, "dis-power-peak");
        thread.setDaemon(true);
        thread.start();
        return result;
    }

    private CompletableFuture<ThrottleLightingProtocol.Settings> exchangeThrottleFlash(
            ThrottleLightingProtocol.Settings changed) {
        CompletableFuture<ThrottleLightingProtocol.Settings> result = new CompletableFuture<>();
        if (!authenticated || otaInProgress || pending != null) {
            result.completeExceptionally(new IllegalStateException(!authenticated
                    ? "车辆尚未完成 Encryption2 认证" : "已有固件或诊断操作正在执行"));
            return result;
        }
        otaInProgress = true;
        Pending readRequest;
        try {
            readRequest = newPending(ThrottleLightingProtocol::isSettingsReply, 5000, false);
        } catch (Throwable error) {
            otaInProgress = false;
            result.completeExceptionally(error);
            return result;
        }
        Thread thread = new Thread(() -> {
            Pending request = readRequest;
            try {
                sendEncryptedRequest(ThrottleLightingProtocol.readSettingsRequest(), request);
                ThrottleLightingProtocol.Settings settings =
                        ThrottleLightingProtocol.readSettings(request.future.get());
                if (changed != null) {
                    request = newPending(ThrottleLightingProtocol::isSettingsReply, 5000, false);
                    sendEncryptedRequest(ThrottleLightingProtocol.setRequest(changed), request);
                    settings = ThrottleLightingProtocol.readSettings(request.future.get());
                    if (!changed.sameSetting(settings)) {
                        throw new IllegalStateException("油门爆闪回执与请求不一致");
                    }
                }
                otaInProgress = false;
                result.complete(settings);
            } catch (Throwable error) {
                completeExceptionally(request, error);
                otaInProgress = false;
                result.completeExceptionally(error);
            }
        }, "dis-throttle-flash");
        thread.setDaemon(true);
        thread.start();
        return result;
    }

    private CompletableFuture<LightingProtocol.Settings> exchangeLighting(
            LightingProtocol.State changed) {
        CompletableFuture<LightingProtocol.Settings> result = new CompletableFuture<>();
        if (!authenticated || otaInProgress || pending != null) {
            result.completeExceptionally(new IllegalStateException(!authenticated
                    ? "车辆尚未完成 Encryption2 认证" : "已有固件或诊断操作正在执行"));
            return result;
        }
        otaInProgress = true;
        Pending readRequest;
        try {
            readRequest = newPending(LightingProtocol::isReply, 5000, false);
        } catch (Throwable error) {
            otaInProgress = false;
            result.completeExceptionally(error);
            return result;
        }
        Thread thread = new Thread(() -> {
            Pending request = readRequest;
            try {
                sendEncryptedRequest(LightingProtocol.readRequest(), request);
                LightingProtocol.Settings settings = LightingProtocol.readSettings(request.future.get());
                if (changed != null) {
                    // The firmware writes both zones atomically; preserve the other zone's live setting.
                    LightingProtocol.Settings expected = settings.with(changed);
                    request = newPending(LightingProtocol::isReply, 5000, false);
                    sendEncryptedRequest(LightingProtocol.setRequest(expected), request);
                    settings = LightingProtocol.readSettings(request.future.get());
                    if (!expected.sameSetting(settings)) {
                        throw new IllegalStateException("固件回执的模式或颜色与请求不一致");
                    }
                }
                otaInProgress = false;
                result.complete(settings);
            } catch (Throwable error) {
                completeExceptionally(request, error);
                otaInProgress = false;
                result.completeExceptionally(error);
            }
        }, "dis-independent-lighting");
        thread.setDaemon(true);
        thread.start();
        return result;
    }

    CompletableFuture<int[]> readPBreathColor() {
        return exchangePBreath(PBreathProtocol.readRequest(), null)
                .thenApply(PBreathProtocol::readColor);
    }

    CompletableFuture<int[]> setPBreathColor(int red, int green, int blue) {
        byte[] request = PBreathProtocol.setRequest(red, green, blue);
        return exchangePBreath(request, new int[]{red, green, blue})
                .thenApply(PBreathProtocol::readColor);
    }

    CompletableFuture<int[]> resetPBreathColor() {
        return exchangePBreath(PBreathProtocol.resetRequest(), new int[]{
                PBreathProtocol.DEFAULT_RED,
                PBreathProtocol.DEFAULT_GREEN,
                PBreathProtocol.DEFAULT_BLUE
        }).thenApply(PBreathProtocol::readColor);
    }

    private CompletableFuture<byte[]> exchangePBreath(byte[] plain, int[] expectedColor) {
        if (!authenticated) {
            return failedPair("车辆尚未完成 Encryption2 认证");
        }
        if (otaInProgress) {
            return failedPair("已有固件或诊断操作正在执行");
        }
        if (pending != null) {
            return failedPair("上一条 BLE 请求尚未完成");
        }

        otaInProgress = true;
        CompletableFuture<byte[]> result = new CompletableFuture<>();
        Pending request;
        try {
            request = newPending(
                    frame -> frame.length >= 7
                            && (frame[3] & 0xFF) == PBreathProtocol.BOARD_ID
                            && (frame[4] & 0xFF) == PBreathProtocol.BT_ID
                            && (frame[5] & 0xFF) == PBreathProtocol.ACK_COMMAND
                            && (frame[6] & 0xFF) == PBreathProtocol.INDEX,
                    5000,
                    false
            );
        } catch (Throwable error) {
            otaInProgress = false;
            return failedPair("无法建立 P 档呼吸灯 BLE 请求：" + safeMessage(error));
        }

        Thread thread = new Thread(() -> {
            try {
                sendEncryptedRequest(plain, request);
                byte[] response = request.future.get();
                PBreathProtocol.readColor(response);
                if (expectedColor != null
                        && !PBreathProtocol.replyMatches(
                        response,
                        expectedColor[0],
                        expectedColor[1],
                        expectedColor[2]
                )) {
                    throw new IllegalStateException("固件回执颜色与请求不一致");
                }
                result.complete(response);
            } catch (Throwable error) {
                completeExceptionally(request, error);
                result.completeExceptionally(error);
            } finally {
                otaInProgress = false;
            }
        }, "dis-p-breath-color");
        thread.setDaemon(true);
        thread.start();
        return result;
    }

    static final class Mz3SpeedToggleState {
        final boolean unlocked;
        final int rawValue;

        Mz3SpeedToggleState(boolean unlocked, int rawValue) {
            this.unlocked = unlocked;
            this.rawValue = rawValue;
        }
    }

    CompletableFuture<Mz3SpeedToggleState> readMz3SpeedUnlock() {
        return exchangeMz3SpeedUnlock(null);
    }

    CompletableFuture<Mz3SpeedToggleState> setMz3SpeedUnlock(boolean unlock) {
        return exchangeMz3SpeedUnlock(unlock);
    }

    private CompletableFuture<Mz3SpeedToggleState> exchangeMz3SpeedUnlock(Boolean targetUnlock) {
        CompletableFuture<Mz3SpeedToggleState> result = new CompletableFuture<>();
        if (!authenticated || otaInProgress || pending != null) {
            result.completeExceptionally(new IllegalStateException(!authenticated
                    ? "车辆尚未完成 Encryption2 认证" : "已有固件或诊断操作正在执行"));
            return result;
        }
        otaInProgress = true;
        Pending initialRequest;
        try {
            if (targetUnlock != null) {
                initialRequest = newPending(
                        VehicleBleClient::isMz3WriteAck,
                        3000,
                        false,
                        false
                );
            } else {
                initialRequest = newPending(
                        frame -> frame.length >= 9
                                && (frame[3] & 0xFF) == DIS_BOARD_ID
                                && (frame[4] & 0xFF) == PROTOCOL2_BT_ID
                                && (frame[5] & 0xFF) == CMD_READ_ACK
                                && (frame[6] & 0xFF) == MZ3_SPEED_TOGGLE_REG,
                        3000,
                        false,
                        false
                );
            }
        } catch (Throwable error) {
            otaInProgress = false;
            result.completeExceptionally(error);
            return result;
        }

        Thread thread = new Thread(() -> {
            Pending activeRequest = initialRequest;
            try {
                if (targetUnlock != null) {
                    int magic = targetUnlock ? MZ3_SPEED_UNLOCK_MAGIC : MZ3_SPEED_LOCK_MAGIC;
                    byte[] payload = new byte[]{(byte) (magic & 0xFF), (byte) ((magic >>> 8) & 0xFF)};
                    sendEncryptedRequest(
                            buildBoardPlainFrame(DIS_BOARD_ID, CMD_WRITE, MZ3_SPEED_TOGGLE_REG, payload),
                            activeRequest
                    );
                    activeRequest.future.get();
                    Thread.sleep(150L);
                    activeRequest = newPending(
                            frame -> frame.length >= 9
                                    && (frame[3] & 0xFF) == DIS_BOARD_ID
                                    && (frame[4] & 0xFF) == PROTOCOL2_BT_ID
                                    && (frame[5] & 0xFF) == CMD_READ_ACK
                                    && (frame[6] & 0xFF) == MZ3_SPEED_TOGGLE_REG,
                            3000,
                            false,
                            false
                    );
                }
                sendEncryptedRequest(
                        buildBoardPlainFrame(DIS_BOARD_ID, CMD_READ, MZ3_SPEED_TOGGLE_REG, new byte[]{0x02}),
                        activeRequest
                );
                byte[] reply = activeRequest.future.get();
                int raw = readUnsignedShortLe(reply, 7);
                boolean unlocked = raw == MZ3_SPEED_UNLOCK_MAGIC;
                if (targetUnlock != null && unlocked != targetUnlock) {
                    throw new IllegalStateException(String.format(
                            Locale.US,
                            "写入校验不一致（回读 0x%04X），请确认已刷入 MZ3 30 可控速度显示固件",
                            raw
                    ));
                }
                releaseRequestBusy(activeRequest);
                result.complete(new Mz3SpeedToggleState(unlocked, raw));
            } catch (Throwable error) {
                completeExceptionally(activeRequest, error);
                releaseRequestBusy(activeRequest);
                result.completeExceptionally(error);
            }
        }, "mz3-speed-toggle");
        thread.setDaemon(true);
        thread.start();
        return result;
    }

    private static boolean isMz3WriteAck(byte[] frame) {
        if (frame == null || frame.length < 7
                || (frame[3] & 0xFF) != DIS_BOARD_ID
                || (frame[4] & 0xFF) != PROTOCOL2_BT_ID
                || (frame[5] & 0xFF) != CMD_WRITE_ACK) {
            return false;
        }
        int arg = frame[6] & 0xFF;
        if (arg == MZ3_SPEED_TOGGLE_REG) {
            return true;
        }
        if (frame.length >= 8 && (frame[7] & 0xFF) == MZ3_SPEED_TOGGLE_REG) {
            return true;
        }
        return frame.length == 7 && arg == 0;
    }

    synchronized CompletableFuture<Void> uploadTftWallpaper(byte[] image, BiConsumer<String, Integer> progress) {
        BluetoothGatt connection = gatt;
        if (!authenticated || connection == null) return failedVoid("请先完成车辆认证。");
        if (otaInProgress || pending != null) return failedVoid("请等待当前操作完成。");
        if (negotiatedMtu < 160) return failedVoid("当前蓝牙连接无法发送壁纸分包，请重新连接后再试。");
        otaInProgress = true;
        CompletableFuture<Void> result = new CompletableFuture<>();
        Thread thread = new Thread(() -> {
            Exception failure = null;
            try {
                TftWallpaperProtocol.upload(new TftWallpaperProtocol.Transport() {
                    @Override public void progress(String stage, int percent) {
                        progress.accept(stage, percent);
                    }

                    @Override public byte[] request(int command, int index, byte[] data, int responseLength)
                            throws Exception {
                        return sendWallpaperFrame(connection, command, index, data, responseLength);
                    }

                    @Override public void pause(int milliseconds) throws InterruptedException {
                        Thread.sleep(milliseconds);
                    }
                }, image);
            } catch (Exception error) {
                failure = error;
            } finally {
                synchronized (VehicleBleClient.this) {
                    if (connection == gatt) otaInProgress = false;
                }
            }
            if (failure == null) result.complete(null);
            else result.completeExceptionally(failure);
        }, "tft-wallpaper-upload");
        thread.setDaemon(true);
        thread.start();
        return result;
    }

    private byte[] sendWallpaperFrame(BluetoothGatt connection, int command, int index, byte[] data, int responseLength)
            throws Exception {
        byte[] plain = TftWallpaperProtocol.tunnelFrame(command, index, data);
        if (responseLength < 0) {
            byte[] wire;
            synchronized (this) {
                if (connection != gatt || !authenticated) throw new IllegalStateException("蓝牙连接已改变。");
                wire = encryption.encryptFrame(nextCounter(), plain);
            }
            writeWire(wire, IAP_GATT_CALLBACK_WAIT_MS, connection);
            return null;
        }
        Pending request;
        synchronized (this) {
            if (connection != gatt || !authenticated) throw new IllegalStateException("蓝牙连接已改变。");
            request = newPending(frame -> TftWallpaperProtocol.isTunnelReply(frame, command, responseLength),
                    5000, false, false);
        }
        try {
            sendEncryptedRequest(plain, request);
            return TftWallpaperProtocol.unwrapTunnelReply(request.future.get(), command, responseLength);
        } catch (Exception error) {
            completeExceptionally(request, error);
            throw error;
        }
    }

    CompletableFuture<TftWifiOtaClient.WifiInfo> readTftWifiInfo() {
        CompletableFuture<TftWifiOtaClient.WifiInfo> result = new CompletableFuture<>();
        if (!authenticated || otaInProgress || pending != null) {
            result.completeExceptionally(new IllegalStateException(
                    !authenticated ? "车辆尚未完成 Encryption2 认证" : "已有固件或诊断操作正在执行"
            ));
            return result;
        }
        otaInProgress = true;
        Pending ssidRequest;
        try {
            ssidRequest = newPending(
                    frame -> isTftReadAck(frame, TFT_WIFI_SSID_REG),
                    3500,
                    false,
                    false
            );
        } catch (Throwable error) {
            otaInProgress = false;
            result.completeExceptionally(error);
            return result;
        }

        Thread thread = new Thread(() -> {
            Pending activeRequest = ssidRequest;
            try {
                // 1. Read 0xE3 (16B SSID; also switches TFT Wi-Fi into GO SoftAP mode)
                sendEncryptedRequest(
                        buildBoardPlainFrame(TFT_BOARD_ID, CMD_READ, TFT_WIFI_SSID_REG, new byte[]{0x10}),
                        activeRequest
                );
                byte[] ssidFrame = activeRequest.future.get();
                String ssid = extractNullTerminatedAscii(ssidFrame, 7, ssidFrame[2] & 0xFF);
                if (ssid.isEmpty()) {
                    throw new IllegalStateException("车机未返回有效 Wi-Fi SSID（可能不支持 Wi-Fi 高速刷写）");
                }

                // 2. Read 0xEB (8B WPA2 password)
                activeRequest = newPending(
                        frame -> isTftReadAck(frame, TFT_WIFI_PASS_REG),
                        3500,
                        false,
                        false
                );
                sendEncryptedRequest(
                        buildBoardPlainFrame(TFT_BOARD_ID, CMD_READ, TFT_WIFI_PASS_REG, new byte[]{0x08}),
                        activeRequest
                );
                byte[] passFrame = activeRequest.future.get();
                String password = extractNullTerminatedAscii(passFrame, 7, passFrame[2] & 0xFF);

                // 3. Read 0xEF (4B IPv4 address, AP encodes 192.168.1.1 as LE 01 01 A8 C0)
                String ip = TftWifiOtaClient.DEFAULT_IP;
                try {
                    activeRequest = newPending(
                            frame -> isTftReadAck(frame, TFT_WIFI_IP_REG),
                            2500,
                            false,
                            false
                    );
                    sendEncryptedRequest(
                            buildBoardPlainFrame(TFT_BOARD_ID, CMD_READ, TFT_WIFI_IP_REG, new byte[]{0x04}),
                            activeRequest
                    );
                    byte[] ipFrame = activeRequest.future.get();
                    if (ipFrame.length >= 11 && (ipFrame[2] & 0xFF) >= 4) {
                        int b0 = ipFrame[7] & 0xFF;
                        int b1 = ipFrame[8] & 0xFF;
                        int b2 = ipFrame[9] & 0xFF;
                        int b3 = ipFrame[10] & 0xFF;
                        if ((b0 | b1 | b2 | b3) != 0) {
                            ip = (b0 == 192 && b1 == 168)
                                    ? String.format(Locale.US, "%d.%d.%d.%d", b0, b1, b2, b3)
                                    : String.format(Locale.US, "%d.%d.%d.%d", b3, b2, b1, b0);
                        }
                    }
                } catch (Throwable ignored) {
                    // Fall back to standard SoftAP gateway 192.168.1.1
                }

                releaseRequestBusy(activeRequest);
                result.complete(new TftWifiOtaClient.WifiInfo(ssid, password, ip));
            } catch (Throwable error) {
                completeExceptionally(activeRequest, error);
                releaseRequestBusy(activeRequest);
                result.completeExceptionally(error);
            }
        }, "tft-wifi-info");
        thread.setDaemon(true);
        thread.start();
        return result;
    }

    private static boolean isTftReadAck(byte[] frame, int reg) {
        return frame != null
                && frame.length >= 7
                && (frame[3] & 0xFF) == TFT_BOARD_ID
                && (frame[4] & 0xFF) == PROTOCOL2_BT_ID
                && (frame[5] & 0xFF) == CMD_READ_ACK
                && (frame[6] & 0xFF) == reg;
    }

    private static String extractNullTerminatedAscii(byte[] data, int offset, int maxLen) {
        int end = Math.min(data.length, offset + maxLen);
        int len = 0;
        while (offset + len < end && data[offset + len] != 0) {
            len++;
        }
        return new String(data, offset, len, StandardCharsets.UTF_8).trim();
    }

    CompletableFuture<Void> startDisOta(
            byte[] firmware,
            boolean f90mProfile,
            boolean fastRequested,
            DisOtaListener otaListener
    ) {
        if (!authenticated) {
            return failedVoid("车辆尚未完成 Encryption2 认证");
        }
        if (otaInProgress) {
            return failedVoid("已有 OTA 或诊断操作正在执行");
        }
        if (firmware == null || firmware.length == 0) {
            return failedVoid("DIS 固件为空");
        }

        String vehicleSerial = serial;
        otaInProgress = true;
        CompletableFuture<Void> result = new CompletableFuture<>();
        Thread thread = new Thread(() -> {
            try {
                boostConnectionForOta(otaListener::onStage);
                DisOtaPlan plan = new DisOtaPlan(
                        firmware,
                        negotiatedMtu,
                        f90mProfile,
                        vehicleSerial,
                        fastRequested
                );
                runDisOta(firmware, plan, otaListener);
                result.complete(null);
            } catch (Throwable error) {
                result.completeExceptionally(error);
            } finally {
                restoreBalancedConnectionPriority();
                otaInProgress = false;
            }
        }, "mzmix-dis-ota");
        thread.setDaemon(true);
        thread.start();
        return result;
    }

    CompletableFuture<Void> startTftOta(
            byte[] firmware,
            TftOtaListener otaListener
    ) {
        if (!authenticated) {
            return failedVoid("车辆尚未完成 Encryption2 认证");
        }
        if (otaInProgress) {
            return failedVoid("已有固件操作正在执行");
        }
        if (firmware == null || firmware.length == 0) {
            return failedVoid("TFT 固件为空");
        }

        otaInProgress = true;
        CompletableFuture<Void> result = new CompletableFuture<>();
        Thread thread = new Thread(() -> {
            try {
                boostConnectionForOta(otaListener::onStage);
                runTftOta(firmware, otaListener);
                result.complete(null);
            } catch (Throwable error) {
                result.completeExceptionally(error);
            } finally {
                restoreBalancedConnectionPriority();
                otaInProgress = false;
            }
        }, "mzmix-tft-ota");
        thread.setDaemon(true);
        thread.start();
        return result;
    }

    private void runTftOta(byte[] firmware, TftOtaListener otaListener) throws Exception {
        MessageDigest md5 = MessageDigest.getInstance("MD5");
        byte[] firmwareMd5 = md5.digest(firmware);
        int crc = calculateIapCrc(firmware);
        byte[] beginPayload = ByteBuffer.allocate(4 + firmwareMd5.length)
                .order(ByteOrder.LITTLE_ENDIAN)
                .putInt(firmware.length)
                .put(firmwareMd5)
                .array();

        otaListener.onStage(
                "TFT OTA：trans_mode=5，IAP BEGIN，size=" + firmware.length
        );
        byte[] beginResponse = sendBoardIapAndWait(
                TFT_BOARD_ID,
                CMD_IAP_BEGIN,
                0,
                beginPayload,
                TFT_BEGIN_TIMEOUT_MS,
                "TFT IAP BEGIN",
                -1
        );
        requireIapSuccess(beginResponse, "TFT IAP BEGIN");

        byte[] beginData = iapPayload(beginResponse);
        boolean newProtocol = beginData.length >= 3;
        int responsePacketCount = newProtocol ? readUnsignedShortLe(beginData, 1) : 0;
        int resumeIndex = 0;
        if (newProtocol && beginData.length >= 7 && (beginData[6] & 0x80) == 0) {
            resumeIndex = readIntLe(beginData, 3);
        }

        int packetCount = (firmware.length + TFT_IAP_LENGTH - 1) / TFT_IAP_LENGTH;
        int packetIndex = resumeIndex > 0 ? resumeIndex + 1 : 0;
        if (packetIndex < 0 || packetIndex > packetCount) {
            throw new IllegalStateException(
                    "TFT 断点索引非法：" + resumeIndex + "/" + packetCount
            );
        }
        otaListener.onStage(
                "TFT IAP BEGIN 成功；responsePackCount=" + responsePacketCount
                        + "，resumeIndex=" + resumeIndex
                        + "，共 " + packetCount + " 包"
        );

        int retryCount = 0;
        int lastPercent = -1;
        while (packetIndex < packetCount) {
            int offset = packetIndex * TFT_IAP_LENGTH;
            int length = Math.min(TFT_IAP_LENGTH, firmware.length - offset);
            byte[] chunk = Arrays.copyOfRange(firmware, offset, offset + length);
            boolean needResponse = !newProtocol
                    || responsePacketCount == 0
                    || (packetIndex + 1) % responsePacketCount == 0
                    || packetIndex == packetCount - 1;
            int indexField = !newProtocol
                    ? packetIndex & 0xFF
                    : responsePacketCount > 0 ? packetIndex % responsePacketCount : 0;

            int ackStatus = 0;
            int acknowledgedIndex = packetIndex;
            if (needResponse) {
                int minimumAckIndex = newProtocol && responsePacketCount > 0
                        ? Math.max(0, packetIndex - responsePacketCount + 1)
                        : packetIndex;
                byte[] response = sendBoardIapAndWait(
                        TFT_BOARD_ID,
                        CMD_IAP_WRITE,
                        indexField & 0xFF,
                        chunk,
                        TFT_WRITE_TIMEOUT_MS,
                        "TFT IAP WRITE " + packetIndex,
                        minimumAckIndex
                );
                ackStatus = response[6] & 0xFF;
                byte[] responseData = iapPayload(response);
                if (responseData.length >= 4) {
                    acknowledgedIndex = readIntLe(responseData, 0);
                }
            } else {
                sendBoardIapNoWait(
                        TFT_BOARD_ID,
                        CMD_IAP_WRITE,
                        indexField & 0xFF,
                        chunk
                );
            }

            if (ackStatus == 5 && retryCount < 3) {
                retryCount++;
                packetIndex = acknowledgedIndex >= 0 && acknowledgedIndex < packetCount
                        ? acknowledgedIndex + 1
                        : packetIndex + 1;
                otaListener.onStage(
                        "TFT 请求重传；已重试 " + retryCount
                                + "/3，从包 " + packetIndex + " 继续"
                );
                continue;
            }
            if (ackStatus != 0) {
                throw new IllegalStateException(
                        "TFT IAP WRITE 失败，status=" + ackStatus
                                + "，packet=" + packetIndex
                );
            }

            retryCount = 0;
            packetIndex++;
            int percent = Math.min(99, (int) (packetIndex * 100L / packetCount));
            if (percent != lastPercent || packetIndex == packetCount) {
                otaListener.onProgress(percent, packetIndex, packetCount);
                lastPercent = percent;
            }
            if (packetIndex < packetCount) {
                Thread.sleep(TFT_SMALL_PACKET_INTERVAL_MS);
            }
        }

        byte[] crcPayload = ByteBuffer.allocate(4)
                .order(ByteOrder.LITTLE_ENDIAN)
                .putInt(crc)
                .array();
        otaListener.onStage(
                "TFT 分包完成，发送 IAP CRC 0x" + String.format(Locale.US, "%08X", crc)
        );
        byte[] crcResponse = sendBoardIapAndWait(
                TFT_BOARD_ID,
                CMD_IAP_CRC,
                0,
                crcPayload,
                TFT_CRC_TIMEOUT_MS,
                "TFT IAP CRC",
                -1
        );
        requireIapSuccess(crcResponse, "TFT IAP CRC");

        otaListener.onStage("TFT IAP CRC 成功，发送 IAP RESET");
        sendBoardIapNoWait(TFT_BOARD_ID, CMD_IAP_RESET, 0, new byte[0]);
        Thread.sleep(IAP_RESET_SETTLE_MS);
        otaListener.onProgress(100, packetCount, packetCount);
        otaListener.onStage("TFT OTA 完成；若蓝牙断开，等待仪表重启");
    }

    private void boostConnectionForOta(java.util.function.Consumer<String> stageLogger) {
        BluetoothGatt activeGatt = gatt;
        if (activeGatt == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        boolean priorityRequested = false;
        if (Build.VERSION.SDK_INT >= 21) {
            try {
                priorityRequested = activeGatt.requestConnectionPriority(
                        BluetoothGatt.CONNECTION_PRIORITY_HIGH
                );
            } catch (Exception ignored) {
            }
        }
        if (stageLogger != null && priorityRequested) {
            stageLogger.accept("BLE OTA 高优先级已启用，MTU=" + negotiatedMtu);
        }
        if (priorityRequested) {
            try {
                Thread.sleep(OTA_PRIORITY_SETTLE_MS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private void restoreBalancedConnectionPriority() {
        BluetoothGatt activeGatt = gatt;
        if (activeGatt == null || Build.VERSION.SDK_INT < 21) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        try {
            activeGatt.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_BALANCED);
        } catch (Exception ignored) {
        }
    }

    private void runDisOta(
            byte[] firmware,
            DisOtaPlan plan,
            DisOtaListener otaListener
    ) throws Exception {
        int crc = calculateIapCrc(firmware);
        int packetCount = plan.packetCount();
        otaListener.onStage(
                "DIS OTA："
                        + (plan.fast
                        ? "224B 扇区对齐模式"
                        : plan.locked
                        ? "128B 稳定模式（F90M 兼容锁定）"
                        : "128B 稳定模式")
                        + "，size=" + firmware.length + "，packets=" + packetCount
        );

        byte[] beginPayload = ByteBuffer.allocate(4)
                .order(ByteOrder.LITTLE_ENDIAN)
                .putInt(firmware.length)
                .array();
        byte[] beginResponse = sendDisIapWithRetry(
                DIS_BOARD_ID,
                CMD_IAP_BEGIN,
                0,
                beginPayload,
                DIS_BEGIN_TIMEOUT_MS,
                "DIS IAP BEGIN",
                -1,
                otaListener
        );
        requireIapSuccess(beginResponse, "DIS IAP BEGIN");

        int retryCount = 0;
        int lastPercent = -1;
        long lastProgressAtMs = 0L;
        for (int packetIndex = 0; packetIndex < packetCount; packetIndex++) {
            byte[] chunk = plan.packet(packetIndex);
            int offset = plan.offset(packetIndex);
            String packetStage = "DIS IAP WRITE " + (packetIndex + 1)
                    + "/" + packetCount
                    + " offset=0x" + String.format(Locale.US, "%X", offset)
                    + " len=" + chunk.length;

            byte[] response = sendDisIapWithRetry(
                    DIS_BOARD_ID,
                    CMD_IAP_WRITE,
                    packetIndex & 0xFF,
                    chunk,
                    DIS_WRITE_TIMEOUT_MS,
                    packetStage,
                    -1,
                    otaListener
            );
            int status = response[6] & 0xFF;
            if (status == 5 && retryCount < 3) {
                retryCount++;
                otaListener.onStage(
                        "DIS 请求重传，第 " + (packetIndex + 1)
                                + " 包，重试 " + retryCount + "/3"
                );
                packetIndex--;
                continue;
            }
            if (status != 0) {
                throw new IllegalStateException(
                        "DIS IAP WRITE 失败，status=" + status
                                + "，packet=" + (packetIndex + 1) + "/" + packetCount
                                + "，index=" + packetIndex
                );
            }
            retryCount = 0;
            int completed = packetIndex + 1;
            int percent = Math.min(99, (int) (completed * 100L / packetCount));
            long now = System.currentTimeMillis();
            if (percent != lastPercent
                    || completed == packetCount
                    || (now - lastProgressAtMs) >= DIS_PROGRESS_MIN_INTERVAL_MS) {
                otaListener.onProgress(percent, completed, packetCount);
                lastPercent = percent;
                lastProgressAtMs = now;
            }
        }

        otaListener.onStage("DIS 分包完成，发送 IAP CRC 0x"
                + String.format(Locale.US, "%08X", crc));
        byte[] crcPayload = ByteBuffer.allocate(4)
                .order(ByteOrder.LITTLE_ENDIAN)
                .putInt(crc)
                .array();
        byte[] crcResponse = sendDisIapWithRetry(
                DIS_BOARD_ID,
                CMD_IAP_CRC,
                0,
                crcPayload,
                DIS_CRC_TIMEOUT_MS,
                "DIS IAP CRC",
                -1,
                otaListener
        );
        requireIapSuccess(crcResponse, "DIS IAP CRC");

        otaListener.onStage("DIS IAP CRC 成功，发送 IAP RESET");
        sendBoardIapNoWait(
                DIS_BOARD_ID,
                CMD_IAP_RESET,
                0,
                new byte[0]
        );
        Thread.sleep(IAP_RESET_SETTLE_MS);
        otaListener.onProgress(100, packetCount, packetCount);
        otaListener.onStage("DIS OTA 完成；若蓝牙断开，等待仪表重启");
    }

    private byte[] sendDisIapWithRetry(
            int boardId,
            int command,
            int index,
            byte[] data,
            int timeoutMs,
            String stage,
            int minimumAckIndex,
            DisOtaListener otaListener
    ) throws Exception {
        for (int attempt = 1; attempt <= DIS_IAP_MAX_ATTEMPTS; attempt++) {
            try {
                return sendBoardIapAndWait(
                        boardId,
                        command,
                        index,
                        data,
                        timeoutMs,
                        stage,
                        minimumAckIndex,
                        false
                );
            } catch (Exception error) {
            if (!isDisIapTimeout(error)
                        || attempt == DIS_IAP_MAX_ATTEMPTS) {
                    throw new IllegalStateException(
                            stage + " 失败（尝试 " + attempt + "/" + DIS_IAP_MAX_ATTEMPTS + "）",
                            error
                    );
                }
                otaListener.onStage(
                        stage + " 未确认，保持连接重试 " + (attempt + 1)
                                + "/" + DIS_IAP_MAX_ATTEMPTS
                );
                Thread.sleep(DIS_IAP_RETRY_DELAY_MS);
            }
        }
        throw new IllegalStateException(stage + " 重试状态异常");
    }

    private static boolean isDisIapTimeout(Throwable error) {
        Throwable current = error;
        while (current != null) {
            if (current instanceof TimeoutException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private byte[] sendBoardIapAndWait(
            int boardId,
            int command,
            int index,
            byte[] data,
            int timeoutMs,
            String stage,
            int minimumAckIndex
    ) throws Exception {
        return sendBoardIapAndWait(
                boardId,
                command,
                index,
                data,
                timeoutMs,
                stage,
                minimumAckIndex,
                true
        );
    }

    private byte[] sendBoardIapAndWait(
            int boardId,
            int command,
            int index,
            byte[] data,
            int timeoutMs,
            String stage,
            int minimumAckIndex,
            boolean disconnectOnTimeout
    ) throws Exception {
        Pending request = newPending(
                frame -> frame.length >= 7
                        && frame[3] == (boardId & 0xFF)
                        && frame[4] == PROTOCOL2_BT_ID
                        && isIapAckCommand(frame[5])
                        && isMatchingIapAck(frame, minimumAckIndex),
                timeoutMs,
                false,
                disconnectOnTimeout
        );
        try {
            sendEncryptedRequest(
                    buildIapPlainFrame(boardId, command, index, data),
                    request
            );
            return request.future.get();
        } catch (Exception error) {
            completeExceptionally(request, error);
            throw new IllegalStateException(stage + " 失败：" + safeMessage(error), error);
        }
    }

    private void sendBoardIapNoWait(
            int boardId,
            int command,
            int index,
            byte[] data
    ) throws Exception {
        sendEncryptedNoWait(
                buildIapPlainFrame(boardId, command, index, data),
                IAP_GATT_CALLBACK_WAIT_MS
        );
    }

    private static byte[] buildIapPlainFrame(
            int boardId,
            int command,
            int index,
            byte[] data
    ) {
        return buildBoardPlainFrame(boardId, command, index, data);
    }

    private static byte[] buildBoardPlainFrame(
            int boardId,
            int command,
            int index,
            byte[] data
    ) {
        if (data.length > 255) {
            throw new IllegalArgumentException("IAP 单包数据超过 255 字节");
        }
        return concat(
                new byte[]{
                        0x5A,
                        (byte) 0xA5,
                        (byte) data.length,
                        PROTOCOL2_BT_ID,
                        (byte) boardId,
                        (byte) command,
                        (byte) index
                },
                data
        );
    }

    private static boolean isIapAckCommand(int command) {
        return command >= CMD_IAP_BEGIN && command <= 11;
    }

    private static boolean isMatchingIapAck(byte[] frame, int minimumAckIndex) {
        if (minimumAckIndex < 0 || (frame[6] & 0xFF) != 0) {
            return true;
        }
        if (frame.length < 11) {
            return true;
        }
        return readIntLe(frame, 7) >= minimumAckIndex;
    }

    private static void requireIapSuccess(byte[] response, String stage) {
        if (response == null || response.length < 7) {
            throw new IllegalStateException(stage + " 应答过短");
        }
        int status = response[6] & 0xFF;
        if (status != 0) {
            throw new IllegalStateException(stage + " 被设备拒绝，status=" + status);
        }
    }

    private static byte[] iapPayload(byte[] response) {
        if (response == null || response.length <= 7) {
            return new byte[0];
        }
        return Arrays.copyOfRange(response, 7, response.length);
    }

    private static int calculateIapCrc(byte[] data) {
        int sum = 0;
        for (byte value : data) {
            sum += value & 0xFF;
        }
        return ~sum;
    }

    private static int readUnsignedShortLe(byte[] data, int offset) {
        return (data[offset] & 0xFF) | ((data[offset + 1] & 0xFF) << 8);
    }

    private static int readIntLe(byte[] data, int offset) {
        return ByteBuffer.wrap(data, offset, 4)
                .order(ByteOrder.LITTLE_ENDIAN)
                .getInt();
    }

    private static String safeMessage(Throwable throwable) {
        Throwable value = throwable;
        while (value.getCause() != null) {
            value = value.getCause();
        }
        return value.getMessage() == null
                ? value.getClass().getSimpleName()
                : value.getMessage();
    }

    boolean hasSavedKey() {
        return savedKey;
    }

    String maskedSerial() {
        if (serial == null || serial.length() < 4) {
            return "****";
        }
        return "****" + serial.substring(serial.length() - 4);
    }

    synchronized void disconnect() {
        disconnect("已断开车辆连接");
    }

    private synchronized void disconnect(String reason) {
        disconnect(reason, new IllegalStateException("Bluetooth disconnected"));
    }

    private synchronized void disconnect(String reason, Throwable error) {
        disconnect(reason, error, true);
    }

    private synchronized void disconnect(String reason, Throwable error, boolean notifyListener) {
        authenticated = false;
        otaInProgress = false;
        clearWriteInProgress();
        closeGatt();
        receiveBuffer.reset();
        Pending request = pending;
        pending = null;
        if (request != null) {
            if (request.timeout != null) request.timeout.cancel(false);
            request.future.completeExceptionally(error);
        }
        if (notifyListener) listener.onDisconnected(reason);
    }

    synchronized void close() {
        disconnect();
        scheduler.shutdownNow();
    }

    CompletableFuture<Identity> precomm() {
        Pending request = newPending(
                frame -> frame.length >= 37
                        && frame[3] == 0x04
                        && frame[5] == 0x5B,
                6000,
                true
        );
        try {
            sendInitial(hex("5AA5003E045B00"));
        } catch (Exception exception) {
            completeExceptionally(request, exception);
        }
        return request.future.thenApply(frame -> {
            savedKey = frame[6] != 0;
            authParameter = Arrays.copyOfRange(frame, 7, 23);
            serialBytes = Arrays.copyOfRange(frame, 23, 37);
            serial = new String(serialBytes, StandardCharsets.US_ASCII)
                    .replace("\0", "")
                    .trim()
                    .toUpperCase(Locale.US);
            if (!serial.matches("[A-Z0-9]{14}")) {
                throw new IllegalStateException("车辆未返回有效的 14 字节序列号");
            }
            Identity identity = new Identity(savedKey, authParameter.clone(), serialBytes.clone(), serial);
            listener.onIdentity(identity);
            return identity;
        });
    }

    CompletableFuture<Void> login(byte[] key16) {
        return precomm().thenCompose(identity -> {
            return login(identity, key16);
        });
    }

    CompletableFuture<Void> login(Identity identity, byte[] key16) {
        if (!identity.savedKey) {
            return failedVoid("车辆没有已保存的 BLE 密码，请先临时配对");
        }
        listener.onStatus("正在使用本机保存的密钥认证…");
        try {
            encryption.establish(key16, identity.authParameter);
            counter = 2;
            highestReceived = -1;
        } catch (Exception exception) {
            return failedVoid(exception.getMessage());
        }
        return authenticate(identity.serialBytes);
    }

    CompletableFuture<byte[]> pair() {
        return precomm().thenCompose(this::pair);
    }

    CompletableFuture<byte[]> pair(Identity identity) {
        if (identity == null) {
            return failedPair("vehicle identity is unavailable");
        }
        CompletableFuture<byte[]> chain = new CompletableFuture<>();
            scheduler.execute(() -> {
                byte[] secret = NinebotEncryption2.randomBytes(32);
                try {
                    encryption.establish(Arrays.copyOfRange(secret, 0, 16), identity.authParameter);
                    counter = 2;
                    highestReceived = -1;
                } catch (Exception exception) {
                    chain.completeExceptionally(exception);
                    return;
                }

                Runnable[] sendAuth = new Runnable[1];
                final int[] index = {0};
                sendAuth[0] = () -> {
                    if (index[0] >= 3) {
                        sendPairingRequest(identity, secret, chain);
                        return;
                    }
                    try {
                        sendEncryptedNoWait(concat(
                                hex("5AA50E3E045D00"),
                                identity.serialBytes
                        ));
                    } catch (Exception exception) {
                        chain.completeExceptionally(exception);
                        return;
                    }
                    index[0]++;
                    scheduler.schedule(sendAuth[0], 510, TimeUnit.MILLISECONDS);
                };
                listener.onStatus("正在准备临时配对…");
                sendAuth[0].run();
            });
        return chain;
    }

    private void sendPairingRequest(
            Identity identity,
            byte[] secret,
            CompletableFuture<byte[]> chain
    ) {
        try {
            encryption.establishPairing(identity.authParameter);
            receiveBuffer.reset();
            highestReceived = -1;
        } catch (Exception exception) {
            chain.completeExceptionally(exception);
            return;
        }

        Pending request = newPending(
                frame -> frame.length >= 7
                        && frame[3] == 0x04
                        && frame[5] == 0x5C
                        && frame[6] != 0,
                60000,
                false
        );
        request.ignoreMacMismatch = true;
        request.interim = frame -> {
            if (frame[6] == 0) {
                listener.onStatus("请在车辆按键上确认配对，最多等待 60 秒…");
            }
        };
        request.future.whenComplete((reply, error) -> {
            if (error != null) {
                chain.completeExceptionally(error);
                return;
            }
            if (reply[6] != 1) {
                chain.completeExceptionally(new IllegalStateException("车辆拒绝临时配对"));
                return;
            }
            try {
                encryption.establish(Arrays.copyOfRange(secret, 0, 16), identity.authParameter);
                receiveBuffer.reset();
                authenticate(identity.serialBytes).whenComplete((unused, authError) -> {
                    if (authError != null) {
                        chain.completeExceptionally(authError);
                    } else {
                        chain.complete(Arrays.copyOfRange(secret, 0, 16));
                    }
                });
            } catch (Exception exception) {
                chain.completeExceptionally(exception);
            } finally {
                Arrays.fill(secret, (byte) 0);
            }
        });
        try {
            sendEncryptedRequest(concat(hex("5AA5203E045C00"), secret), request);
            listener.onStatus("配对请求已发送，请在车辆按键上确认…");
        } catch (Exception exception) {
            completeExceptionally(request, exception);
        }
    }

    private CompletableFuture<Void> authenticate(byte[] vehicleSerialBytes) {
        Pending request = newPending(
                frame -> frame.length >= 7
                        && frame[3] == 0x04
                        && frame[5] == 0x5D,
                6000,
                false
        );
        request.ignoreMacMismatch = true;
        try {
            sendEncryptedRequest(
                    concat(hex("5AA50E3E045D00"), vehicleSerialBytes),
                    request
            );
        } catch (Exception exception) {
            completeExceptionally(request, exception);
        }
        return request.future.thenAccept(frame -> {
            if (frame[6] != 1) {
                throw new IllegalStateException("车辆拒绝认证");
            }
            authenticated = true;
            listener.onAuthenticated();
        });
    }

    private synchronized Pending newPending(FramePredicate predicate, long timeoutMs, boolean initial) {
        return newPending(predicate, timeoutMs, initial, true);
    }

    private synchronized Pending newPending(
            FramePredicate predicate,
            long timeoutMs,
            boolean initial,
            boolean disconnectOnTimeout
    ) {
        if (gatt == null || scheduler.isShutdown()) {
            throw new IllegalStateException("Bluetooth disconnected");
        }
        if (pending != null) {
            throw new IllegalStateException("上一条 BLE 请求尚未完成");
        }
        Pending request = new Pending(predicate, initial, gatt);
        pending = request;
        request.timeout = scheduler.schedule(() -> {
            synchronized (VehicleBleClient.this) {
                if (pending == request) {
                    if (disconnectOnTimeout) {
                        listener.onLog("车辆响应超时，已断开连接");
                        disconnect("车辆响应超时，已断开连接",
                                new TimeoutException("车辆响应超时；连接已停止以确保状态确定"));
                    } else {
                        pending = null;
                        listener.onLog("车辆响应超时（保持蓝牙连接）");
                        request.future.completeExceptionally(
                                new TimeoutException("车辆响应超时，请稍后重试"));
                    }
                }
            }
        }, timeoutMs, TimeUnit.MILLISECONDS);
        return request;
    }

    private void sendInitial(byte[] plain) throws Exception {
        writeWire(encryption.encryptInitial(plain));
    }

    private void sendEncryptedNoWait(byte[] plain) throws Exception {
        sendEncryptedNoWait(plain, 1500);
    }

    private void sendEncryptedNoWait(byte[] plain, long gattCallbackWaitMs)
            throws Exception {
        int requestCounter = nextCounter();
        writeWire(encryption.encryptFrame(requestCounter, plain), gattCallbackWaitMs);
    }

    private void sendEncryptedRequest(byte[] plain, Pending request) throws Exception {
        byte[] wire;
        synchronized (this) {
            if (pending != request || request.future.isDone() || gatt != request.connection) {
                throw new IllegalStateException("Bluetooth request belongs to a stopped connection");
            }
            int requestCounter = nextCounter();
            request.requestCounter = requestCounter;
            wire = encryption.encryptFrame(requestCounter, plain);
        }
        writeWire(wire, 1500, request.connection);
    }

    private int nextCounter() {
        int value = counter++;
        if (value > 0xFFFF) {
            throw new IllegalStateException("Encryption2 counter exhausted");
        }
        return value;
    }

    private void writeWire(byte[] wire) {
        writeWire(wire, 1500);
    }

    private void writeWire(byte[] wire, long callbackWaitMs) {
        BluetoothGatt expectedGatt = gatt;
        writeWire(wire, callbackWaitMs, expectedGatt);
    }

    private void writeWire(byte[] wire, long callbackWaitMs, BluetoothGatt expectedGatt) {
        final BluetoothGattCharacteristic channel;
        synchronized (this) {
            if (tx == null || expectedGatt == null || expectedGatt != gatt) {
                throw new IllegalStateException("Bluetooth write channel is unavailable");
            }
            channel = tx;
        }
        int writeType =
                (channel.getProperties()
                        & BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
                        ? BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                        : BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT;
        boolean noResponse =
                writeType == BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE;
        long effectiveWaitMs = noResponse
                ? (assumeNoResponseCallbacksMissing ? 0 : Math.min(callbackWaitMs, IAP_GATT_CALLBACK_WAIT_MS))
                : callbackWaitMs;
        if (effectiveWaitMs > 0) {
            long deadline = System.currentTimeMillis() + effectiveWaitMs;
            synchronized (writeLock) {
                while (writeInProgress && expectedGatt == gatt) {
                    long remaining = deadline - System.currentTimeMillis();
                    if (remaining <= 0) {
                        break;
                    }
                    try {
                        writeLock.wait(remaining);
                    } catch (InterruptedException exception) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        }
        synchronized (this) {
            if (expectedGatt != gatt || channel != tx) {
                throw new IllegalStateException("Bluetooth connection changed before write");
            }
            if (writeInProgress) {
                // Some Android controllers omit callbacks for write-without-response.
                writeInProgress = false;
                if (noResponse) assumeNoResponseCallbacksMissing = true;
            }
            writeInProgress = true;
            try {
                boolean accepted;
                if (Build.VERSION.SDK_INT >= 33) {
                    accepted = expectedGatt.writeCharacteristic(channel, wire, writeType)
                            == android.bluetooth.BluetoothStatusCodes.SUCCESS;
                } else {
                    channel.setWriteType(writeType);
                    channel.setValue(wire);
                    accepted = expectedGatt.writeCharacteristic(channel);
                }
                if (!accepted) {
                    clearWriteInProgress();
                    throw new IllegalStateException("Android rejected the Bluetooth write");
                }
            } catch (SecurityException error) {
                clearWriteInProgress();
                handlePermissionRevoked(error);
                throw error;
            }
        }
    }

    private void clearWriteInProgress() {
        synchronized (writeLock) {
            writeInProgress = false;
            writeLock.notifyAll();
        }
    }

    private void enableNotifications() {
        if (gatt == null || rx == null) {
            fail("车辆通知通道不可用");
            return;
        }
        try {
            if (!gatt.setCharacteristicNotification(rx, true)) {
                fail("无法启用车辆通知");
                return;
            }
            BluetoothGattDescriptor descriptor = rx.getDescriptor(CCCD);
            if (descriptor == null) {
                fail("车辆通知描述符缺失");
                return;
            }
            boolean indicationOnly =
                    (rx.getProperties() & BluetoothGattCharacteristic.PROPERTY_NOTIFY) == 0
                            && (rx.getProperties()
                            & BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0;
            descriptor.setValue(
                    indicationOnly
                            ? BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                            : BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            );
            writeInProgress = true;
            if (!gatt.writeDescriptor(descriptor)) {
                writeInProgress = false;
                fail("无法写入通知描述符");
            }
        } catch (SecurityException error) {
            handlePermissionRevoked(error);
        }
    }

    private void startHandshake() {
        final BluetoothGatt handshakeGatt = gatt;
        try {
            encryption = new NinebotEncryption2(deviceName);
        } catch (Exception exception) {
            fail("Encryption2 初始化失败: " + exception.getMessage());
            return;
        }
        listener.onStatus("蓝牙通道已连接，正在识别车辆…");
        precomm().whenComplete((identity, error) -> {
            synchronized (VehicleBleClient.this) {
                if (error != null && handshakeGatt != null && handshakeGatt == gatt) {
                    fail(error.getMessage());
                }
            }
        });
    }

    private void handleNotification(byte[] value) {
        try {
            for (byte[] wire : receiveBuffer.append(value)) dispatchFrame(wire);
        } catch (Exception exception) {
            fail("处理车辆通知失败: " + exception.getMessage());
        }
    }

    private void dispatchFrame(byte[] wire) throws Exception {
        Pending request = pending;
        if (request == null) {
            return;
        }
        byte[] plain;
        if (request.initial) {
            plain = encryption.decryptInitial(wire);
        } else {
            NinebotEncryption2.DecryptedFrame decoded = encryption.decryptFrame(wire);
            if (!decoded.valid) {
                if (request.ignoreMacMismatch) {
                    listener.onLog("忽略配对/切换密钥期间的旧会话响应帧（MAC 不匹配）");
                    return;
                }
                throw new SecurityException("车辆响应 MAC 校验失败");
            }
            if (decoded.counter <= highestReceived) {
                return;
            }
            highestReceived = decoded.counter;
            counter = Math.max(counter, decoded.counter + 1);
            plain = decoded.plain;
        }
        if (plain.length < 7 || plain.length != (plain[2] & 0xFF) + 7) {
            throw new IllegalStateException("车辆响应长度字段不一致");
        }
        if (request.predicate.matches(plain)) {
            pending = null;
            request.timeout.cancel(false);
            request.future.complete(plain);
        } else if (request.interim != null) {
            request.interim.accept(plain);
        }
    }

    private synchronized void completeExceptionally(Pending request, Throwable throwable) {
        if (pending == request) {
            pending = null;
        }
        request.timeout.cancel(false);
        request.future.completeExceptionally(throwable);
    }

    private synchronized void releaseRequestBusy(Pending request) {
        if (request.connection == gatt) otaInProgress = false;
    }

    private CompletableFuture<Void> failedVoid(String message) {
        CompletableFuture<Void> future = new CompletableFuture<>();
        future.completeExceptionally(new IllegalStateException(message));
        return future;
    }

    private CompletableFuture<byte[]> failedPair(String message) {
        CompletableFuture<byte[]> future = new CompletableFuture<>();
        future.completeExceptionally(new IllegalStateException(message));
        return future;
    }

    private synchronized void fail(String message) {
        listener.onLog(message);
        disconnect(message);
    }

    private synchronized void handlePermissionRevoked(SecurityException error) {
        disconnect("蓝牙权限已失效，请重新授权后连接", error);
    }

    private synchronized void closeGatt() {
        BluetoothGatt oldGatt = gatt;
        gatt = null;
        tx = null;
        rx = null;
        if (oldGatt != null) {
            try {
                oldGatt.disconnect();
            } catch (SecurityException ignored) {
            } catch (Exception ignored) {
            }
            try {
                oldGatt.close();
            } catch (SecurityException ignored) {
            } catch (Exception ignored) {
            }
        }
    }

    private final BluetoothGattCallback gattCallback = new BluetoothGattCallback() {
        @Override
        public void onCharacteristicWrite(
                BluetoothGatt callbackGatt,
                BluetoothGattCharacteristic characteristic,
                int status
        ) {
            synchronized (VehicleBleClient.this) {
                if (callbackGatt != gatt) return;
                clearWriteInProgress();
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    listener.onLog("GATT write status=" + status);
                    Pending request = pending;
                    if (request != null && !request.future.isDone()) {
                        completeExceptionally(request, new GattWriteException(status));
                    }
                }
            }
        }

        @Override
        public void onConnectionStateChange(BluetoothGatt callbackGatt, int status, int newState) {
            synchronized (VehicleBleClient.this) {
                if (callbackGatt != gatt) return;
                if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                    negotiatedMtu = 23;
                    listener.onStatus("GATT 已连接，正在协商 MTU…");
                    try {
                        if (!callbackGatt.requestMtu(517)) {
                            callbackGatt.discoverServices();
                        }
                    } catch (SecurityException error) {
                        handlePermissionRevoked(error);
                    }
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    disconnect("车辆蓝牙已断开");
                } else if (status != BluetoothGatt.GATT_SUCCESS) {
                    fail("GATT 连接失败，status=" + status);
                }
            }
        }

        @Override
        public void onMtuChanged(BluetoothGatt callbackGatt, int mtu, int status) {
            synchronized (VehicleBleClient.this) {
                if (callbackGatt != gatt) return;
                if (status == BluetoothGatt.GATT_SUCCESS && mtu > 23) {
                    negotiatedMtu = mtu;
                }
                listener.onLog("MTU=" + mtu + " status=" + status);
                try {
                    callbackGatt.discoverServices();
                } catch (SecurityException error) {
                    handlePermissionRevoked(error);
                }
            }
        }

        @Override
        public void onServicesDiscovered(BluetoothGatt callbackGatt, int status) {
            synchronized (VehicleBleClient.this) {
                if (callbackGatt != gatt) return;
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    fail("服务发现失败，status=" + status);
                    return;
                }
                BluetoothGattService service = callbackGatt.getService(SERVICE_NORDIC);
                UUID txUuid = TX_NORDIC;
                UUID rxUuid = RX_NORDIC;
                if (service == null) {
                    service = callbackGatt.getService(SERVICE_NINEBOT);
                    txUuid = TX_NINEBOT;
                    rxUuid = RX_NINEBOT;
                }
                if (service == null) {
                    logGattInventory(callbackGatt);
                    fail("该设备没有官方 Ninebot GATT 服务；可能是选错 BLE 设备，未发送握手");
                    return;
                } else {
                    listener.onLog("匹配 Ninebot service=" + service.getUuid());
                    tx = service.getCharacteristic(txUuid);
                    rx = service.getCharacteristic(rxUuid);
                }
                if (tx == null || rx == null) {
                    logGattInventory(callbackGatt);
                    fail("Ninebot GATT 服务存在，但没有预期的写入/通知特征");
                    return;
                }
                listener.onLog(
                        String.format(
                                Locale.US,
                                "tx_properties=0x%02x rx_properties=0x%02x",
                                tx.getProperties(),
                                rx.getProperties()
                        )
                );
                enableNotifications();
            }
        }

        @Override
        public void onDescriptorWrite(BluetoothGatt callbackGatt, BluetoothGattDescriptor descriptor, int status) {
            synchronized (VehicleBleClient.this) {
                if (callbackGatt != gatt) return;
                clearWriteInProgress();
                if (status == BluetoothGatt.GATT_SUCCESS && CCCD.equals(descriptor.getUuid())) {
                    startHandshake();
                } else {
                    fail("启用车辆通知失败，status=" + status);
                }
            }
        }

        @Override
        public void onCharacteristicChanged(BluetoothGatt callbackGatt, BluetoothGattCharacteristic characteristic) {
            synchronized (VehicleBleClient.this) {
                if (callbackGatt != gatt) return;
                clearWriteInProgress();
                if (RX_NORDIC.equals(characteristic.getUuid())
                        || RX_NINEBOT.equals(characteristic.getUuid())) {
                    handleNotification(characteristic.getValue());
                }
            }
        }
    };

    private void logGattInventory(BluetoothGatt callbackGatt) {
        int serviceIndex = 0;
        for (BluetoothGattService service : callbackGatt.getServices()) {
            serviceIndex++;
            listener.onLog(
                    "GATT service[" + serviceIndex + "] " + service.getUuid()
            );
            for (BluetoothGattCharacteristic characteristic : service.getCharacteristics()) {
                listener.onLog(
                        String.format(
                                Locale.US,
                                "  char %s properties=0x%02x",
                                characteristic.getUuid(),
                                characteristic.getProperties()
                        )
                );
            }
        }
    }

    static final class Identity {
        final boolean savedKey;
        final byte[] authParameter;
        final byte[] serialBytes;
        final String serial;

        Identity(boolean savedKey, byte[] authParameter, byte[] serialBytes, String serial) {
            this.savedKey = savedKey;
            this.authParameter = authParameter;
            this.serialBytes = serialBytes;
            this.serial = serial;
        }
    }

    private static final class Pending {
        final FramePredicate predicate;
        final boolean initial;
        final BluetoothGatt connection;
        final CompletableFuture<byte[]> future = new CompletableFuture<>();
        ScheduledFuture<?> timeout;
        JavaConsumer<byte[]> interim;
        int requestCounter;
        boolean ignoreMacMismatch;

        Pending(FramePredicate predicate, boolean initial, BluetoothGatt connection) {
            this.predicate = predicate;
            this.initial = initial;
            this.connection = connection;
        }
    }

    private static final class GattWriteException extends Exception {
        GattWriteException(int status) {
            super("BLE GATT 写入失败，status=" + status);
        }
    }

    @FunctionalInterface
    private interface FramePredicate {
        boolean matches(byte[] frame);
    }

    @FunctionalInterface
    private interface JavaConsumer<T> {
        void accept(T value);
    }

    private static byte[] concat(byte[]... values) {
        int length = 0;
        for (byte[] value : values) {
            length += value.length;
        }
        byte[] result = new byte[length];
        int offset = 0;
        for (byte[] value : values) {
            System.arraycopy(value, 0, result, offset, value.length);
            offset += value.length;
        }
        return result;
    }

    private static byte[] hex(String value) {
        byte[] result = new byte[value.length() / 2];
        for (int index = 0; index < result.length; index++) {
            result[index] = (byte) Integer.parseInt(
                    value.substring(index * 2, index * 2 + 2),
                    16
            );
        }
        return result;
    }

    private static String maskAddress(String address) {
        if (address == null || address.length() < 5) {
            return "****";
        }
        return "****" + address.substring(address.length() - 5);
    }
}

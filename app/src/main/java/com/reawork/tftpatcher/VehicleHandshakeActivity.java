package com.reawork.tftpatcher;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class VehicleHandshakeActivity extends Activity implements VehicleBleClient.Listener {
    private static final int REQUEST_PERMISSIONS = 2001;
    private static final int REQUEST_PICK_DIS_FIRMWARE = 2002;
    private static final int REQUEST_PICK_TFT_FIRMWARE = 2003;
    private static final String FIRMWARE_MZMIX_V1 = "MZMIX2024";
    private static final String FIRMWARE_MZMIX_V2 = "未测试固件";
    private static final String FIRMWARE_MZ3_30 = "MZ3 30";
    private static final String FIRMWARE_FZ330 = "FZ330";
    private static final String FIRMWARE_MMAX2_110P = "Mmax2 110P";
    private static final String FIRMWARE_MZMIX25 = "MZ MIX 25";
    private static final String FIRMWARE_F2Z_110 = "F2z 110";
    private static final String FIRMWARE_F2Z_110MAX = "F2z 110 Max";
    private static final String FIRMWARE_CZ90 = "Cz90";
    private static final String DIS_STOCK_ASSET =
            "DIS_WMDLB25FKA0960_v601_blueEncrypt.bin";
    private static final String DIS_STOCK_SHA256 =
            "7b1fe3e991e46bd17ae0f5bfd817efcaa00b94a4c895b58752c1e3742321e6f5";
    private static final String DIS_SPEED_ASSET =
            "DIS_WMDLB25FKA0960_v601_speed.bin";
    private static final String DIS_SPEED_SHA256 =
            "896707acff852ba2c8902ad6c9b424690130e72b3b2f5094ea0f0b3939b99973";
    private static final String DIS_UNLOCK_VOLTAGE_V1_ASSET =
            "DIS_WMDLB25FKA0960_v601_display_full_v4_time_voltage_v1_blueEncrypt.bin";
    private static final String DIS_UNLOCK_VOLTAGE_V1_SHA256 =
            "aa3f4c55aab061a9b5f76fc685369572c4e5a19d352325501c93997c66763260";
    private static final String DIS_UNLOCK_VOLTAGE_V2_ASSET =
            "DIS_WMDLB25FKA0960_v601_display_full_v4_time_voltage_v2_index33_blueEncrypt.bin";
    private static final String DIS_UNLOCK_VOLTAGE_V2_SHA256 =
            "eefcb3c7a4a13f295e041a79b0ff09ac0cc434e37a0f8db7102446c5ae1c74dc";
    private static final String DIS_STOCK_VOLTAGE_V1_ASSET =
            "DIS_WMDLB25FKA0960_v601_time_voltage_v1_blueEncrypt.bin";
    private static final String DIS_STOCK_VOLTAGE_V1_SHA256 =
            "406b2d3bc67ca73159d2308975d3db827d80671427859fbf133c3147034d803a";
    private static final String DIS_STOCK_VOLTAGE_V2_ASSET =
            "DIS_WMDLB25FKA0960_v601_time_voltage_v2_index33_blueEncrypt.bin";
    private static final String DIS_STOCK_VOLTAGE_V2_SHA256 =
            "9374be930b5c176270a3c2e0001a9fbfe8b1ac5095c890a1db170822beaf23e5";
    private static final int DIS_ENCRYPTED_SIZE = 385024;
    private static final String MZ3_30_ORIGINAL_ASSET =
            "MZ3_30_original.bin";
    private static final String MZ3_30_ORIGINAL_SHA256 =
            "05ce8df3d7e987291254e627da1e5dcac31f27fdbb03bb125ce5d23c099cd1ac";
    private static final String MZ3_30_SPEED_ASSET =
            "MZ3_30_speed.bin";
    private static final String MZ3_30_SPEED_SHA256 =
            "120cae28f60ea52fcf0f595800867916f84127822aebfc741eb09438649a6d24";
    private static final int MZ3_30_ENCRYPTED_SIZE = 418104;
    private static final String FZ330_DIS_STOCK_ASSET =
            "FZ330_DIS_61358_stock.bin";
    private static final String FZ330_DIS_STOCK_SHA256 =
            "87b9c481a582a1d8f7ee98728470778fda569b98ef75d44415e075ffdbc2d86d";
    private static final String FZ330_DIS_SPEED_ASSET =
            "FZ330_DIS_61358_speed_v4.bin";
    private static final String FZ330_DIS_SPEED_SHA256 =
            "911364703f9833233b3b25f21ce02428cae53942d85f029fe1f1bcb85bf0f7f0";
    private static final int FZ330_DIS_ENCRYPTED_SIZE = 404728;
    private static final String MMAX2_110P_STOCK_ASSET =
            "MMAX2_110P_stock.bin";
    private static final String MMAX2_110P_STOCK_SHA256 =
            "412b037f2ddc043316cfb90625535be7cca685c630ff4b65d0d29f38c536d28c";
    private static final String MMAX2_110P_SPEED_ASSET =
            "MMAX2_110P_speed.bin";
    private static final String MMAX2_110P_SPEED_SHA256 =
            "0e463517e5e06d547525681e459807b21bc81496dd5c38d7d322e5e330a82641";
    private static final int MMAX2_110P_ENCRYPTED_SIZE = 431312;
    private static final String MZMIX25_STOCK_ASSET =
            "MZMIX25_stock.bin";
    private static final String MZMIX25_STOCK_SHA256 =
            "10c06f9fb2fafeeefa9d6b5b5f2a23a571afa5b0392d961de9343c7299b835fe";
    private static final String MZMIX25_SPEED_ASSET =
            "MZMIX25_speed.bin";
    private static final String MZMIX25_SPEED_SHA256 =
            "c0023c8fbddc0ad9cc258203511becc8228633adf437f8a322c0b1369bc519bc";
    private static final int MZMIX25_ENCRYPTED_SIZE = 412736;
    private static final String TFT_STOCK_ASSET =
            "TFT_Z019CYX25E8C8297_v341_blueEncrypt.bin";
    private static final String TFT_STOCK_SHA256 =
            "6610f143cc2c11b0ede7815db923e775f0751aea42653995b7eb063c02583bfa";
    private static final int TFT_ENCRYPTED_SIZE = 1791280;
    // The previous F2z assets were originally named with an incorrect 110MAX
    // suffix. Keep the legacy asset filename so existing app packages remain
    // compatible, but map it only to the F2z 110 profile.
    private static final String F2Z_110_TFT_ASSET =
            "F2Z_110MAX_TFT_v342.bin";
    private static final String F2Z_110_TFT_SHA256 =
            "65973f1858607d63f0a0f2e98580fcb1f835e1afc5280c5bcfcae788775acfc1";
    private static final int F2Z_110_TFT_ENCRYPTED_SIZE = 1791552;
    private static final String F2Z_110_DIS_STOCK_ASSET =
            "F2Z_DIS_v865_stock.bin";
    private static final String F2Z_110_DIS_STOCK_SHA256 =
            "67550fb0783ce6d202b0437d656d4a0c5049b34d567785166303061c66bea9d4";
    private static final String F2Z_110_DIS_RESCUE_ASSET =
            "F2Z_DIS_v865_rescue.bin";
    private static final String F2Z_110_DIS_RESCUE_SHA256 =
            "3737f0a709b95820035c4f44ec458784eaab8545e5068dded0aa653a5baf72c9";
    private static final String F2Z_110_DIS_SPEED_ASSET =
            "F2Z_DIS_v865_25.bin";
    private static final String F2Z_110_DIS_SPEED_SHA256 =
            "8ada27246f41818f41cc9333c0eff4798119b578fa7abb0e6c61165f21861672";
    private static final int F2Z_110_DIS_ENCRYPTED_SIZE = 412840;
    private static final String F2Z_110MAX_DIS_2401_STOCK_ASSET =
            "F2Z_110MAX_DIS_2401_stock.bin";
    private static final String F2Z_110MAX_DIS_2401_STOCK_SHA256 =
            "d75f06bab03a5d5c774066b00f5dfb3878c66dee5dfe8e1d795459dbad4740f2";
    private static final String F2Z_110MAX_DIS_2401_SPEED_ASSET =
            "F2Z_110MAX_DIS_2401_speed.bin";
    private static final String F2Z_110MAX_DIS_2401_SPEED_SHA256 =
            "30f8b20f906e0fbe3b8988970099cb7aa4873ebe4c53358f57671ee8e0fb37e0";
    private static final int F2Z_110MAX_DIS_2401_ENCRYPTED_SIZE = 423320;
    private static final String CZ90_DIS_STOCK_ASSET =
            "CZ90_DIS_v1323_stock.bin";
    private static final String CZ90_DIS_STOCK_SHA256 =
            "9d214c1871fc2f4217e8e72eb7333d0ec6d1dfb6f70e89661e22c0fe2106c88d";
    private static final String CZ90_DIS_SPEED_ASSET =
            "CZ90_DIS_v1323_speed.bin";
    private static final String CZ90_DIS_SPEED_SHA256 =
            "657e0498c52c3b9372eb41b84afc8543b04ec82545c63aaaa23d6df0c9bae927";
    private static final int CZ90_DIS_ENCRYPTED_SIZE = 438024;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable finishScanRunnable = this::finishScan;
    private final Map<String, ScanHit> scanHits = new LinkedHashMap<>();

    private BluetoothAdapter adapter;
    private VehicleBleClient client;
    private PairingKeyStore keyStore;
    private Button scanButton;
    private Button unfilteredScanButton;
    private Button pairButton;
    private Button pBreathColorButton;
    private Button runningLightButton;
    private Button powerDiagnosticButton;
    private PowerDiagnosticDialog powerDiagnosticDialog;
    private PowerPeakDialog powerPeakDialog;
    private long powerPeakOpenEpoch;
    private Button pBreathFirmwareButton;
    private LinearLayout lightingSection;
    private TextInputLayout firmwareSelector;
    private MaterialAutoCompleteTextView firmwareDropdown;
    private PopupWindow firmwarePopup;
    private Button disStockButton;
    private Button disSpeedButton;
    private Button disF2zRescueButton;
    private TextView thirdPartyNoticeView;
    private Button disUnlockVoltageButton;
    private Button disStockVoltageButton;
    private Button tftStockButton;
    private Button selectDisFirmwareButton;
    private Button writeSelectedDisButton;
    private Button selectTftFirmwareButton;
    private Button writeSelectedTftButton;
    private Button disconnectButton;
    private TextView statusDotView;
    private TextView deviceNameView;
    private TextView deviceMetaView;
    private TextView connectionPillView;
    private TextView operationStateView;
    private TextView operationModelView;
    private TextView progressFileNameView;
    private TextView progressPercentView;
    private TextView progressDetailView;
    private LinearLayout progressGroup;
    private ProgressBar progressBar;
    private CheckBox autoRestartCheck;
    private TextView reportView;
    private TextView customFirmwareInfo;
    private boolean scanning;
    private boolean pendingUnfilteredScan;
    private boolean activeScanUnfiltered;
    private boolean pairingInProgress;
    private boolean otaInProgress;
    private boolean lightCommandInProgress;
    private long otaProgressStartedAtMs;
    private long otaProgressLastAtMs;
    private int otaProgressLastPacket;
    private double otaSmoothedMsPerPacket;
    private int lastHandleLightColor = 0xFFFF40A0;
    private final LightingProtocol.State[] lastLighting = {
            LightingProtocol.defaultState(LightingProtocol.PARKING),
            LightingProtocol.defaultState(LightingProtocol.RUNNING)
    };
    private byte[] selectedDisFirmware;
    private byte[] selectedTftFirmware;
    private String selectedDisFirmwareName = "";
    private String selectedTftFirmwareName = "";
    private String selectedDisFirmwareSha256 = "";
    private String selectedTftFirmwareSha256 = "";
    private String selectedFirmware = FIRMWARE_MZMIX_V2;
    private VehicleBleClient.Identity currentIdentity;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.rgb(5, 6, 9));
        getWindow().setNavigationBarColor(Color.rgb(5, 6, 9));
        BluetoothManager manager = (BluetoothManager) getSystemService(Context.BLUETOOTH_SERVICE);
        adapter = manager == null ? null : manager.getAdapter();
        keyStore = new PairingKeyStore(this);
        client = new VehicleBleClient(this, this);
        View content = createContentView();
        content.setAlpha(0f);
        setContentView(content);
        content.animate()
                .alpha(1f)
                .setDuration(380)
                .setInterpolator(new android.view.animation.DecelerateInterpolator())
                .start();
        if (savedInstanceState == null) {
            content.postDelayed(this::showStartupDisclaimer, 260);
        }
    }

    private View createContentView() {
        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackgroundColor(Color.rgb(5, 6, 9));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.rgb(5, 6, 9));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(20), dp(20), dp(32));
        GradientDrawable backdrop = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{
                        Color.rgb(4, 5, 8),
                        Color.rgb(10, 12, 17),
                        Color.rgb(28, 9, 14)
                }
        );
        root.setBackground(backdrop);
        scroll.addView(root);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        LinearLayout headerText = new LinearLayout(this);
        headerText.setOrientation(LinearLayout.VERTICAL);
        header.addView(headerText, new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
        ));

        TextView title = new TextView(this);
        title.setText("九号调试");
        title.setTextColor(Color.rgb(245, 247, 250));
        title.setTextSize(29);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        headerText.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("连接车辆，调整灯光");
        subtitle.setTextColor(Color.rgb(132, 142, 158));
        subtitle.setTextSize(14);
        subtitle.setPadding(0, dp(4), 0, 0);
        headerText.addView(subtitle);

        LinearLayout deviceCard = new LinearLayout(this);
        deviceCard.setOrientation(LinearLayout.HORIZONTAL);
        deviceCard.setGravity(Gravity.CENTER_VERTICAL);
        deviceCard.setPadding(dp(18), dp(18), dp(18), dp(18));
        deviceCard.setBackground(createCardBackground(
                Color.rgb(18, 20, 26),
                Color.rgb(48, 49, 59),
                26
        ));
        LinearLayout.LayoutParams deviceCardParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        deviceCardParams.topMargin = dp(22);
        root.addView(deviceCard, deviceCardParams);

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.app_icon_eye);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setPadding(dp(10), dp(10), dp(10), dp(10));
        icon.setBackground(createCardBackground(
                Color.rgb(31, 20, 24),
                Color.rgb(82, 45, 53),
                18
        ));
        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(
                dp(64),
                dp(64)
        );
        iconParams.rightMargin = dp(15);
        deviceCard.addView(icon, iconParams);

        LinearLayout deviceText = new LinearLayout(this);
        deviceText.setOrientation(LinearLayout.VERTICAL);
        deviceCard.addView(deviceText, new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
        ));

        TextView currentDeviceLabel = new TextView(this);
        currentDeviceLabel.setText("当前设备");
        currentDeviceLabel.setTextColor(Color.rgb(132, 142, 158));
        currentDeviceLabel.setTextSize(12);
        deviceText.addView(currentDeviceLabel);

        deviceNameView = new TextView(this);
        deviceNameView.setText("等待选择车辆");
        deviceNameView.setTextColor(Color.rgb(245, 247, 250));
        deviceNameView.setTextSize(20);
        deviceNameView.setTypeface(Typeface.DEFAULT_BOLD);
        deviceNameView.setPadding(0, dp(4), 0, dp(3));
        deviceText.addView(deviceNameView);

        deviceMetaView = new TextView(this);
        deviceMetaView.setText("扫描后显示车辆信息");
        deviceMetaView.setTextColor(Color.rgb(132, 142, 158));
        deviceMetaView.setTextSize(12);
        deviceText.addView(deviceMetaView);

        connectionPillView = new TextView(this);
        connectionPillView.setText("未连接");
        connectionPillView.setTextSize(12);
        connectionPillView.setTypeface(Typeface.DEFAULT_BOLD);
        connectionPillView.setGravity(Gravity.CENTER);
        connectionPillView.setPadding(dp(12), dp(7), dp(12), dp(7));
        LinearLayout.LayoutParams pillParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        pillParams.leftMargin = dp(10);
        deviceCard.addView(connectionPillView, pillParams);
        renderConnectionPill(false, false);

        LinearLayout statusCard = new LinearLayout(this);
        statusCard.setOrientation(LinearLayout.VERTICAL);
        statusCard.setPadding(dp(18), dp(17), dp(18), dp(17));
        statusCard.setBackground(createCardBackground(
                Color.rgb(13, 16, 22),
                Color.rgb(39, 43, 54),
                22
        ));
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        statusParams.topMargin = dp(16);
        root.addView(statusCard, statusParams);

        LinearLayout statusLine = new LinearLayout(this);
        statusLine.setOrientation(LinearLayout.HORIZONTAL);
        statusLine.setGravity(Gravity.CENTER_VERTICAL);
        statusCard.addView(statusLine, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        statusDotView = new TextView(this);
        statusDotView.setText("●");
        statusDotView.setTextColor(Color.rgb(91, 99, 114));
        statusDotView.setTextSize(12);
        LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        dotParams.rightMargin = dp(9);
        statusLine.addView(statusDotView, dotParams);

        operationStateView = new TextView(this);
        operationStateView.setText("等待连接车辆");
        operationStateView.setTextColor(Color.rgb(232, 237, 243));
        operationStateView.setTextSize(13);
        operationStateView.setTypeface(Typeface.DEFAULT_BOLD);
        statusLine.addView(operationStateView, new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
        ));

        autoRestartCheck = new CheckBox(this);
        autoRestartCheck.setText("完成后自动重启");
        autoRestartCheck.setTextColor(Color.rgb(160, 169, 184));
        autoRestartCheck.setTextSize(12);
        autoRestartCheck.setChecked(true);
        autoRestartCheck.setClickable(false);
        autoRestartCheck.setFocusable(false);
        autoRestartCheck.setButtonTintList(new ColorStateList(
                new int[][]{new int[]{}},
                new int[]{Color.rgb(238, 75, 88)}
        ));
        statusLine.addView(autoRestartCheck);

        progressGroup = new LinearLayout(this);
        progressGroup.setOrientation(LinearLayout.VERTICAL);
        progressGroup.setVisibility(View.GONE);
        LinearLayout.LayoutParams progressGroupParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        progressGroupParams.topMargin = dp(15);
        statusCard.addView(progressGroup, progressGroupParams);

        LinearLayout progressHeader = new LinearLayout(this);
        progressHeader.setOrientation(LinearLayout.HORIZONTAL);
        progressHeader.setGravity(Gravity.CENTER_VERTICAL);
        progressGroup.addView(progressHeader, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        progressFileNameView = new TextView(this);
        progressFileNameView.setText("firmware.bin");
        progressFileNameView.setTextColor(Color.rgb(198, 206, 218));
        progressFileNameView.setTextSize(12);
        progressHeader.addView(progressFileNameView, new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
        ));

        progressPercentView = new TextView(this);
        progressPercentView.setText("0%");
        progressPercentView.setTextColor(Color.rgb(238, 75, 88));
        progressPercentView.setTextSize(12);
        progressPercentView.setTypeface(Typeface.DEFAULT_BOLD);
        progressHeader.addView(progressPercentView);

        progressBar = new ProgressBar(
                this,
                null,
                android.R.attr.progressBarStyleHorizontal
        );
        progressBar.setMax(100);
        progressBar.setProgress(0);
        progressBar.setProgressTintList(
                ColorStateList.valueOf(Color.rgb(238, 75, 88))
        );
        progressBar.setProgressBackgroundTintList(
                ColorStateList.valueOf(Color.rgb(48, 52, 63))
        );
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(6)
        );
        barParams.topMargin = dp(9);
        progressGroup.addView(progressBar, barParams);

        progressDetailView = new TextView(this);
        progressDetailView.setText("准备写入");
        progressDetailView.setTextColor(Color.rgb(122, 132, 148));
        progressDetailView.setTextSize(11);
        progressDetailView.setPadding(0, dp(8), 0, 0);
        progressGroup.addView(progressDetailView);

        View settingsAnchor = createSectionLabel("车辆连接");
        root.addView(settingsAnchor);

        LinearLayout connectionCard = new LinearLayout(this);
        connectionCard.setOrientation(LinearLayout.VERTICAL);
        connectionCard.setPadding(dp(12), dp(12), dp(12), dp(12));
        connectionCard.setBackground(createCardBackground(
                Color.rgb(13, 16, 22),
                Color.rgb(39, 43, 54),
                22
        ));
        root.addView(connectionCard, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        scanButton = createActionButton("扫描车辆", true);
        scanButton.setTextSize(13);
        scanButton.setOnClickListener(view -> startScan());

        unfilteredScanButton = createActionButton("全部设备", false);
        unfilteredScanButton.setTextSize(13);
        unfilteredScanButton.setOnClickListener(view -> startUnfilteredScan());
        pairButton = createActionButton("配对认证", false);
        pairButton.setTextSize(13);
        pairButton.setEnabled(false);
        pairButton.setOnClickListener(view -> confirmPairing());
        addTwoColumnActions(connectionCard, scanButton, pairButton, 8);

        unfilteredScanButton.setContentDescription("扫描全部 BLE 广播");
        disconnectButton = createActionButton("断开连接", false);
        disconnectButton.setEnabled(false);
        disconnectButton.setOnClickListener(view -> {
            client.disconnect();
            updateConnectionUi(false);
        });
        addTwoColumnActions(connectionCard, unfilteredScanButton, disconnectButton, 0);


        root.addView(createSectionLabel("固件型号"));

        LinearLayout selectorCard = new LinearLayout(this);
        selectorCard.setOrientation(LinearLayout.VERTICAL);
        selectorCard.setPadding(dp(12), dp(12), dp(12), dp(12));
        selectorCard.setBackground(createCardBackground(
                Color.rgb(13, 16, 22),
                Color.rgb(39, 43, 54),
                22
        ));
        root.addView(selectorCard, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        firmwareSelector = createFirmwareDropdown();
        selectorCard.addView(firmwareSelector, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        lightingSection = new LinearLayout(this);
        lightingSection.setOrientation(LinearLayout.VERTICAL);
        lightingSection.setVisibility(FIRMWARE_MZMIX_V1.equals(selectedFirmware)
                ? View.VISIBLE : View.GONE);
        root.addView(lightingSection, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        lightingSection.addView(createSectionLabel("灯光设置"));
        LinearLayout pBreathCard = new LinearLayout(this);
        pBreathCard.setOrientation(LinearLayout.VERTICAL);
        pBreathCard.setPadding(dp(12), dp(12), dp(12), dp(12));
        pBreathCard.setBackground(createCardBackground(
                Color.rgb(13, 16, 22), Color.rgb(39, 43, 54), 22
        ));
        lightingSection.addView(pBreathCard, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        TextView pBreathHelp = new TextView(this);
        pBreathHelp.setText("P 档与行车灯独立设置 · 支持功率爆闪");
        pBreathHelp.setTextColor(Color.rgb(145, 154, 169));
        pBreathHelp.setTextSize(12);
        pBreathHelp.setLineSpacing(dp(3), 1f);
        pBreathHelp.setPadding(dp(6), dp(2), dp(6), dp(10));
        pBreathCard.addView(pBreathHelp);
        pBreathFirmwareButton = createOperationButton(
                "灯效固件 v6\nMZMIX2024 · DIS v601"
        );
        pBreathFirmwareButton.setEnabled(false);
        pBreathFirmwareButton.setOnClickListener(view -> confirmPBreathFirmwareOta());

        pBreathColorButton = createActionButton("P 档灯", false);
        pBreathColorButton.setEnabled(false);
        pBreathColorButton.setOnClickListener(view -> showLightingPicker(LightingProtocol.PARKING));
        runningLightButton = createActionButton("行车灯", false);
        runningLightButton.setEnabled(false);
        runningLightButton.setOnClickListener(view -> showLightingPicker(LightingProtocol.RUNNING));
        addTwoColumnActions(pBreathCard, pBreathColorButton, runningLightButton, 8);
        powerDiagnosticButton = createActionButton("功率诊断", false);
        powerDiagnosticButton.setEnabled(false);
        powerDiagnosticButton.setOnClickListener(view -> showPowerDiagnostic());
        addAction(pBreathCard, powerDiagnosticButton, 0);
        addCollapsibleSection(pBreathCard, "配套固件", pBreathFirmwareButton);

        LinearLayout operationCard = new LinearLayout(this);
        operationCard.setOrientation(LinearLayout.VERTICAL);
        operationCard.setPadding(dp(8), dp(8), dp(8), dp(8));
        operationCard.setBackground(createCardBackground(
                Color.rgb(16, 18, 24),
                Color.rgb(43, 47, 58),
                24
        ));
        addCollapsibleSection(root, "原厂固件", operationCard);

        operationModelView = new TextView(this);
        operationModelView.setText(
                "当前固件方案 · " + FIRMWARE_MZMIX_V2
                        + "\n以下操作用于恢复所选型号的原厂固件"
        );
        operationModelView.setTextColor(Color.rgb(145, 154, 169));
        operationModelView.setTextSize(12);
        operationModelView.setLineSpacing(dp(3), 1f);
        operationModelView.setPadding(dp(16), dp(12), dp(16), dp(8));
        operationCard.addView(operationModelView);

        disStockButton = createOperationButton(
                "DIS · 仪表控制器\n恢复原厂仪表固件"
        );
        disStockButton.setEnabled(false);
        disStockButton.setOnClickListener(view -> confirmDisStockOta());
        addOperation(operationCard, disStockButton, 8);

        tftStockButton = createOperationButton(
                "TFT · 彩屏仪表\n恢复原厂固件 · v341",
                R.drawable.ic_display_tile
        );
        tftStockButton.setEnabled(false);
        tftStockButton.setOnClickListener(view -> confirmTftOta());
        addOperation(operationCard, tftStockButton, 0);

        LinearLayout advancedCard = new LinearLayout(this);
        advancedCard.setOrientation(LinearLayout.VERTICAL);
        advancedCard.setPadding(dp(12), dp(12), dp(12), dp(12));
        advancedCard.setBackground(createCardBackground(
                Color.rgb(13, 16, 22),
                Color.rgb(39, 43, 54),
                22
        ));
        addCollapsibleSection(root, "其他固件", advancedCard);

        disSpeedButton = createOperationButton(
                "DIS · 仪表控制器\nMZMIX2024 · 仅写入速度解锁"
        );
        disSpeedButton.setEnabled(false);
        disSpeedButton.setOnClickListener(view -> confirmDisSpeedOta());
        addOperation(advancedCard, disSpeedButton, 8);

        disF2zRescueButton = createOperationButton(
                "DIS · F2z 110\nMZ2024 兼容救砖固件"
        );
        disF2zRescueButton.setEnabled(false);
        disF2zRescueButton.setVisibility(View.GONE);
        disF2zRescueButton.setOnClickListener(view -> confirmF2zRescueOta());
        addOperation(advancedCard, disF2zRescueButton, 8);

        thirdPartyNoticeView = new TextView(this);
        thirdPartyNoticeView.setText("第三方用户上传固件");
        thirdPartyNoticeView.setTextColor(Color.rgb(139, 146, 160));
        thirdPartyNoticeView.setTextSize(10);
        thirdPartyNoticeView.setLetterSpacing(0.04f);
        thirdPartyNoticeView.setPadding(
                dp(18),
                dp(1),
                dp(18),
                dp(9)
        );
        thirdPartyNoticeView.setVisibility(View.GONE);
        advancedCard.addView(thirdPartyNoticeView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        disUnlockVoltageButton = createOperationButton(
                "DIS · 显示解锁\nMZMIX2024 · 未测试固件"
        );
        disUnlockVoltageButton.setEnabled(false);
        disUnlockVoltageButton.setOnClickListener(view -> confirmDisVoltageOta(false));
        addOperation(advancedCard, disUnlockVoltageButton, 8);

        disStockVoltageButton = createOperationButton(
                "DIS · 原厂基线\nMZMIX2024 · 未测试固件"
        );
        disStockVoltageButton.setEnabled(false);
        disStockVoltageButton.setOnClickListener(view -> confirmDisVoltageOta(true));
        addOperation(advancedCard, disStockVoltageButton, 8);

        LinearLayout customCard = new LinearLayout(this);
        customCard.setOrientation(LinearLayout.VERTICAL);
        customCard.setPadding(dp(12), dp(12), dp(12), dp(12));
        customCard.setBackground(createCardBackground(
                Color.rgb(13, 16, 22),
                Color.rgb(39, 43, 54),
                22
        ));
        addCollapsibleSection(root, "本地固件", customCard);

        customFirmwareInfo = new TextView(this);
        customFirmwareInfo.setText("未选择文件");
        customFirmwareInfo.setTextColor(Color.rgb(145, 154, 169));
        customFirmwareInfo.setTextSize(12);
        customFirmwareInfo.setLineSpacing(dp(3), 1f);
        customFirmwareInfo.setPadding(dp(6), dp(2), dp(6), dp(10));
        customCard.addView(customFirmwareInfo);

        selectDisFirmwareButton = createActionButton("选择 DIS", false);
        selectDisFirmwareButton.setEnabled(false);
        selectDisFirmwareButton.setOnClickListener(view -> chooseFirmwareFile(false));

        writeSelectedDisButton = createActionButton("写入 DIS", true);
        writeSelectedDisButton.setEnabled(false);
        writeSelectedDisButton.setOnClickListener(view -> confirmSelectedFirmwareOta(false));
        addTwoColumnActions(customCard, selectDisFirmwareButton, writeSelectedDisButton, 8);

        selectTftFirmwareButton = createActionButton("选择 TFT", false);
        selectTftFirmwareButton.setEnabled(false);
        selectTftFirmwareButton.setOnClickListener(view -> chooseFirmwareFile(true));

        writeSelectedTftButton = createActionButton("写入 TFT", true);
        writeSelectedTftButton.setEnabled(false);
        writeSelectedTftButton.setOnClickListener(view -> confirmSelectedFirmwareOta(true));
        addTwoColumnActions(customCard, selectTftFirmwareButton, writeSelectedTftButton, 0);

        reportView = new TextView(this);
        reportView.setText("READY");
        reportView.setTextIsSelectable(true);
        reportView.setTextColor(Color.rgb(183, 199, 211));
        reportView.setTextSize(12);
        reportView.setTypeface(Typeface.MONOSPACE);
        reportView.setLineSpacing(dp(3), 1f);
        reportView.setPadding(dp(16), dp(16), dp(16), dp(16));
        reportView.setMinHeight(dp(140));
        reportView.setBackground(createCardBackground(
                Color.rgb(8, 11, 16),
                Color.rgb(38, 46, 58),
                18
        ));
        addCollapsibleSection(root, "运行记录", reportView);

        shell.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
        ));
        shell.addView(createBottomNavigation(scroll));
        return shell;
    }

    private void addCollapsibleSection(LinearLayout parent, String title, View content) {
        LinearLayout section = new LinearLayout(this);
        section.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams sectionParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        sectionParams.topMargin = dp(10);
        parent.addView(section, sectionParams);
        Button header = createActionButton(title + "  ›", false);
        header.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        header.setTextSize(13);
        header.setContentDescription(title + "，点击展开");
        section.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48)
        ));
        content.setVisibility(View.GONE);
        LinearLayout.LayoutParams contentParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                content instanceof Button ? dp(68) : ViewGroup.LayoutParams.WRAP_CONTENT
        );
        contentParams.topMargin = dp(6);
        section.addView(content, contentParams);
        header.setOnClickListener(view -> {
            boolean expanded = content.getVisibility() != View.VISIBLE;
            content.setVisibility(expanded ? View.VISIBLE : View.GONE);
            header.setText(title + (expanded ? "  ⌄" : "  ›"));
            header.setContentDescription(title + (expanded ? "，点击收起" : "，点击展开"));
        });
    }

    private TextView createHeaderIconButton(String text) {
        TextView button = new TextView(this);
        button.setText(text);
        button.setTextColor(Color.rgb(214, 220, 230));
        button.setTextSize(22);
        button.setGravity(Gravity.CENTER);
        button.setBackground(createCardBackground(
                Color.rgb(18, 20, 26),
                Color.rgb(43, 47, 58),
                16
        ));
        return button;
    }

    private Button createOperationButton(String text) {
        return createOperationButton(text, R.drawable.ic_board_tile);
    }

    private Button createOperationButton(String text, int iconResource) {
        Button button = createActionButton(text, false);
        button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        button.setTextSize(14);
        button.setLineSpacing(dp(4), 1f);
        button.setPadding(dp(18), 0, dp(18), 0);
        button.setCompoundDrawablesWithIntrinsicBounds(
                iconResource,
                0,
                R.drawable.ic_chevron_right,
                0
        );
        button.setCompoundDrawablePadding(dp(12));
        button.setBackground(createOperationRowBackground());
        return button;
    }

    private StateListDrawable createOperationRowBackground() {
        StateListDrawable states = new StateListDrawable();
        states.addState(
                new int[]{android.R.attr.state_pressed},
                createButtonShape(Color.rgb(32, 36, 45), Color.TRANSPARENT)
        );
        states.addState(
                new int[]{android.R.attr.state_focused},
                createButtonShape(Color.rgb(34, 27, 32), Color.rgb(88, 49, 57))
        );
        states.addState(
                new int[]{},
                createButtonShape(Color.TRANSPARENT, Color.TRANSPARENT)
        );
        return states;
    }

    private void addOperation(
            LinearLayout parent,
            Button button,
            int bottomMargin
    ) {
        if (parent.getChildCount() > 0
                && parent.getChildAt(parent.getChildCount() - 1) instanceof Button) {
            View divider = new View(this);
            divider.setBackgroundColor(Color.rgb(35, 39, 49));
            LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(1)
            );
            dividerParams.leftMargin = dp(16);
            dividerParams.rightMargin = dp(16);
            parent.addView(divider, dividerParams);
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(68)
        );
        params.bottomMargin = dp(bottomMargin);
        parent.addView(button, params);
    }

    private void renderConnectionPill(boolean connected, boolean authenticated) {
        if (connectionPillView == null) {
            return;
        }
        connectionPillView.setText(
                authenticated ? "已握手" : connected ? "已连接" : "未连接"
        );
        connectionPillView.setTextColor(connected
                ? Color.rgb(238, 75, 88)
                : Color.rgb(132, 142, 158));
        connectionPillView.setBackground(createCardBackground(
                connected
                        ? Color.rgb(43, 24, 29)
                        : Color.rgb(20, 23, 30),
                connected
                        ? Color.rgb(106, 53, 62)
                        : Color.rgb(52, 57, 69),
                18
        ));
    }

    private LinearLayout createBottomNavigation(ScrollView scroll) {
        LinearLayout navigation = new LinearLayout(this);
        navigation.setOrientation(LinearLayout.HORIZONTAL);
        navigation.setGravity(Gravity.CENTER);
        navigation.setPadding(dp(10), dp(8), dp(10), dp(8));
        navigation.setBackground(createCardBackground(
                Color.rgb(12, 14, 19),
                Color.rgb(35, 39, 49),
                0
        ));

        TextView home = createNavigationItem("⌂\n连接");
        TextView settings = createNavigationItem("⚙\n设置");
        settings.setContentDescription("设置");
        styleNavigationItem(home, true);
        styleNavigationItem(settings, false);
        navigation.addView(home, weightedNavigationParams());
        navigation.addView(settings, weightedNavigationParams());

        home.setOnClickListener(view -> scroll.smoothScrollTo(0, 0));
        settings.setOnClickListener(view -> openSettings());
        return navigation;
    }

    private TextView createNavigationItem(String text) {
        TextView item = new TextView(this);
        item.setText(text);
        item.setTextSize(12);
        item.setGravity(Gravity.CENTER);
        item.setLineSpacing(dp(3), 1f);
        item.setPadding(dp(10), dp(8), dp(10), dp(8));
        item.setMinHeight(dp(54));
        return item;
    }

    private LinearLayout.LayoutParams weightedNavigationParams() {
        return new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
        );
    }

    private void styleNavigationItem(TextView item, boolean active) {
        if (item == null) {
            return;
        }
        item.setTextColor(active
                ? Color.rgb(238, 75, 88)
                : Color.rgb(132, 142, 158));
        item.setTypeface(active ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        item.setBackground(createCardBackground(
                active ? Color.rgb(35, 22, 26) : Color.TRANSPARENT,
                active ? Color.rgb(88, 49, 57) : Color.TRANSPARENT,
                14
        ));
    }

    private void openSettings() {
        if (isFinishing() || isDestroyed()) return;
        startActivity(new Intent(this, SettingsActivity.class));
        overridePendingTransition(R.anim.settings_page_enter, R.anim.settings_page_exit);
    }

    private void showStartupDisclaimer() {
        if (isFinishing() || isDestroyed()) {
            return;
        }

        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCancelable(false);
        dialog.setCanceledOnTouchOutside(false);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(24), dp(22), dp(24), dp(20));
        card.setBackground(createDisclaimerBackground());
        card.setElevation(dp(18));

        LinearLayout badgeRow = new LinearLayout(this);
        badgeRow.setOrientation(LinearLayout.HORIZONTAL);
        badgeRow.setGravity(Gravity.CENTER_VERTICAL);

        View badgeDot = new View(this);
        GradientDrawable badgeDotShape = new GradientDrawable();
        badgeDotShape.setColor(Color.rgb(238, 75, 88));
        badgeDotShape.setCornerRadius(dp(99));
        badgeDot.setBackground(badgeDotShape);
        badgeRow.addView(badgeDot, new LinearLayout.LayoutParams(dp(7), dp(7)));

        TextView badge = new TextView(this);
        badge.setText("使用前须知");
        badge.setTextColor(Color.rgb(238, 75, 88));
        badge.setTextSize(10);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setLetterSpacing(0.16f);
        LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        badgeParams.leftMargin = dp(9);
        badgeRow.addView(badge, badgeParams);
        card.addView(badgeRow);

        TextView title = new TextView(this);
        title.setText("免责声明");
        title.setTextColor(Color.rgb(248, 249, 251));
        title.setTextSize(26);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setLetterSpacing(0.02f);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        titleParams.topMargin = dp(10);
        card.addView(title, titleParams);

        TextView subtitle = new TextView(this);
        subtitle.setText("确认型号后再写入");
        subtitle.setTextColor(Color.rgb(143, 153, 169));
        subtitle.setTextSize(12);
        subtitle.setLetterSpacing(0.03f);
        LinearLayout.LayoutParams subtitleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        subtitleParams.topMargin = dp(5);
        card.addView(subtitle, subtitleParams);

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);

        TextView notice = new TextView(this);
        notice.setText(
                "本工具用于个人设备调试与维护。写入前请确认车型、仪表和固件匹配。"
                        + "误刷可能导致仪表或车辆不可用、失去保修，后果由使用者承担。"
                        + "第三方固件请自行核验来源与完整性。"
        );
        notice.setTextColor(Color.rgb(207, 214, 225));
        notice.setTextSize(14);
        notice.setLineSpacing(dp(5), 1f);
        notice.setTypeface(Typeface.DEFAULT);
        body.addView(notice, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        LinearLayout resellerWarning = new LinearLayout(this);
        resellerWarning.setOrientation(LinearLayout.VERTICAL);
        resellerWarning.setPadding(dp(16), dp(14), dp(16), dp(14));
        resellerWarning.setBackground(createCardBackground(
                Color.rgb(39, 21, 26),
                Color.rgb(114, 43, 53),
                16
        ));

        TextView warningLabel = new TextView(this);
        warningLabel.setText("免费与付费");
        warningLabel.setTextColor(Color.rgb(247, 111, 124));
        warningLabel.setTextSize(11);
        warningLabel.setTypeface(Typeface.DEFAULT_BOLD);
        warningLabel.setLetterSpacing(0.08f);
        resellerWarning.addView(warningLabel);

        TextView warningText = new TextView(this);
        warningText.setText("本工具免费。倒卖和任何收费与开发者无关，请勿付费获取。");
        warningText.setTextColor(Color.rgb(244, 213, 218));
        warningText.setTextSize(14);
        warningText.setLineSpacing(dp(5), 1f);
        LinearLayout.LayoutParams warningTextParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        warningTextParams.topMargin = dp(7);
        resellerWarning.addView(warningText, warningTextParams);

        LinearLayout.LayoutParams warningParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        warningParams.topMargin = dp(18);
        body.addView(resellerWarning, warningParams);

        ScrollView bodyScroll = new ScrollView(this);
        bodyScroll.setFillViewport(false);
        bodyScroll.setVerticalScrollBarEnabled(false);
        bodyScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        bodyScroll.addView(body);
        int screenHeight = getResources().getDisplayMetrics().heightPixels;
        int bodyHeight = Math.min(dp(320), Math.max(dp(190), screenHeight - dp(360)));
        LinearLayout.LayoutParams bodyParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                bodyHeight
        );
        bodyParams.topMargin = dp(20);
        card.addView(bodyScroll, bodyParams);

        LinearLayout buttonRow = new LinearLayout(this);
        buttonRow.setOrientation(LinearLayout.HORIZONTAL);

        Button exitButton = createActionButton("退出", false);
        exitButton.setOnClickListener(view -> {
            dialog.dismiss();
            finishAndRemoveTask();
        });
        LinearLayout.LayoutParams exitParams = new LinearLayout.LayoutParams(
                0,
                dp(52),
                0.38f
        );
        exitParams.rightMargin = dp(6);
        buttonRow.addView(exitButton, exitParams);

        Button continueButton = createActionButton("我已知晓并继续", true);
        continueButton.setOnClickListener(view -> dialog.dismiss());
        LinearLayout.LayoutParams continueParams = new LinearLayout.LayoutParams(
                0,
                dp(52),
                0.62f
        );
        continueParams.leftMargin = dp(6);
        buttonRow.addView(continueButton, continueParams);

        LinearLayout.LayoutParams buttonRowParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        buttonRowParams.topMargin = dp(20);
        card.addView(buttonRow, buttonRowParams);

        dialog.setContentView(card);
        dialog.setOnShowListener(ignored -> {
            Window window = dialog.getWindow();
            if (window == null) {
                return;
            }
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams windowParams = window.getAttributes();
            windowParams.gravity = Gravity.CENTER;
            windowParams.dimAmount = 0.78f;
            window.setAttributes(windowParams);
            int screenWidth = getResources().getDisplayMetrics().widthPixels;
            int dialogWidth = Math.min(dp(430), Math.round(screenWidth * 0.92f));
            window.setLayout(dialogWidth, ViewGroup.LayoutParams.WRAP_CONTENT);
        });
        dialog.show();
    }

    private GradientDrawable createDisclaimerBackground() {
        GradientDrawable background = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{
                        Color.rgb(31, 24, 29),
                        Color.rgb(16, 19, 27),
                        Color.rgb(12, 15, 21)
                }
        );
        background.setCornerRadius(dp(26));
        background.setStroke(dp(1), Color.rgb(82, 53, 62));
        return background;
    }

    private TextView createSectionLabel(String text) {
        TextView label = new TextView(this);
        label.setText(text);
        label.setTextColor(Color.rgb(145, 154, 169));
        label.setTextSize(12);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setLetterSpacing(0.04f);
        label.setPadding(dp(3), dp(22), 0, dp(9));
        return label;
    }

    private Button createActionButton(String text, boolean primary) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(15);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setPadding(dp(18), 0, dp(18), 0);
        button.setStateListAnimator(null);
        button.setBackground(createButtonBackground(primary));
        button.setTextColor(new ColorStateList(
                new int[][]{
                        new int[]{-android.R.attr.state_enabled},
                        new int[]{}
                },
                new int[]{
                        primary
                                ? Color.rgb(117, 81, 89)
                                : Color.rgb(83, 91, 105),
                        Color.rgb(245, 247, 250)
                }
        ));
        return button;
    }

    private void addAction(LinearLayout root, Button button, int bottomMargin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(54)
        );
        params.bottomMargin = dp(bottomMargin);
        root.addView(button, params);
    }

    private void addTwoColumnActions(
            LinearLayout parent,
            Button left,
            Button right,
            int bottomMargin
    ) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(52)
        );
        rowParams.bottomMargin = dp(bottomMargin);
        parent.addView(row, rowParams);

        LinearLayout.LayoutParams leftParams = new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.MATCH_PARENT,
                1f
        );
        leftParams.rightMargin = dp(5);
        row.addView(left, leftParams);

        LinearLayout.LayoutParams rightParams = new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.MATCH_PARENT,
                1f
        );
        rightParams.leftMargin = dp(5);
        row.addView(right, rightParams);
    }

    private GradientDrawable createCardBackground(int fill, int stroke, int radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(radiusDp));
        drawable.setStroke(dp(1), stroke);
        return drawable;
    }

    private StateListDrawable createButtonBackground(boolean primary) {
        StateListDrawable states = new StateListDrawable();
        int normalFill = primary ? Color.rgb(216, 54, 70) : Color.rgb(22, 26, 34);
        int pressedFill = primary ? Color.rgb(244, 77, 94) : Color.rgb(34, 40, 52);
        int disabledFill = primary ? Color.rgb(48, 24, 29) : Color.rgb(14, 17, 23);
        int normalStroke = primary ? Color.rgb(245, 93, 108) : Color.rgb(55, 61, 75);

        states.addState(
                new int[]{-android.R.attr.state_enabled},
                createButtonShape(disabledFill, Color.rgb(38, 42, 51))
        );
        states.addState(
                new int[]{android.R.attr.state_pressed},
                createButtonShape(pressedFill, normalStroke)
        );
        states.addState(
                new int[]{android.R.attr.state_focused},
                createButtonShape(pressedFill, Color.rgb(238, 75, 88))
        );
        states.addState(new int[]{}, createButtonShape(normalFill, normalStroke));
        return states;
    }

    private GradientDrawable createButtonShape(int fill, int stroke) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(16));
        shape.setStroke(dp(1), stroke);
        return shape;
    }

    private TextInputLayout createFirmwareDropdown() {
        TextInputLayout container = new TextInputLayout(this);
        container.setHint("固件型号");
        container.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        container.setBoxBackgroundColor(Color.rgb(17, 20, 27));
        container.setBoxStrokeColorStateList(new ColorStateList(
                new int[][]{
                        new int[]{android.R.attr.state_focused},
                        new int[]{}
                },
                new int[]{
                        Color.rgb(238, 75, 88),
                        Color.rgb(55, 61, 75)
                }
        ));
        container.setBoxStrokeColor(Color.rgb(238, 75, 88));
        container.setBoxStrokeWidth(dp(1));
        container.setBoxStrokeWidthFocused(dp(2));
        container.setBoxCornerRadii(dp(16), dp(16), dp(16), dp(16));
        container.setHintTextColor(new ColorStateList(
                new int[][]{
                        new int[]{android.R.attr.state_focused},
                        new int[]{}
                },
                new int[]{
                        Color.rgb(238, 75, 88),
                        Color.rgb(132, 142, 158)
                }
        ));
        container.setEndIconMode(TextInputLayout.END_ICON_CUSTOM);
        container.setEndIconDrawable(R.drawable.ic_dropdown_arrow);
        container.setEndIconTintList(ColorStateList.valueOf(Color.rgb(190, 199, 211)));
        container.setEndIconOnClickListener(view -> showFirmwarePopup());

        MaterialAutoCompleteTextView dropdown = new MaterialAutoCompleteTextView(this);
        dropdown.setInputType(InputType.TYPE_NULL);
        dropdown.setKeyListener(null);
        dropdown.setCursorVisible(false);
        dropdown.setTextColor(Color.rgb(245, 247, 250));
        dropdown.setTextSize(15);
        dropdown.setTypeface(Typeface.DEFAULT_BOLD);
        dropdown.setThreshold(Integer.MAX_VALUE);
        dropdown.setText(FIRMWARE_MZMIX_V2, false);
        dropdown.setOnClickListener(view -> showFirmwarePopup());
        dropdown.setOnFocusChangeListener((view, hasFocus) -> {
            if (hasFocus) {
                dropdown.dismissDropDown();
            }
        });

        container.addView(dropdown, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(56)
        ));
        firmwareDropdown = dropdown;
        return container;
    }

    private void showFirmwarePopup() {
        if (otaInProgress) {
            return;
        }
        if (firmwarePopup != null && firmwarePopup.isShowing()) {
            firmwarePopup.dismiss();
            return;
        }

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(9), dp(10), dp(9), dp(9));
        content.setBackground(createDropdownPopupBackground());

        TextView heading = new TextView(this);
        heading.setText("可用固件");
        heading.setTextColor(Color.rgb(133, 145, 162));
        heading.setTextSize(10);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        heading.setLetterSpacing(0.12f);
        heading.setPadding(dp(10), dp(4), dp(10), dp(7));
        content.addView(heading);

        String[] profiles = {
                FIRMWARE_MZMIX_V1,
                FIRMWARE_MZMIX_V2,
                FIRMWARE_MZ3_30,
                FIRMWARE_FZ330,
                FIRMWARE_MMAX2_110P,
                FIRMWARE_MZMIX25,
                FIRMWARE_F2Z_110,
                FIRMWARE_F2Z_110MAX,
                FIRMWARE_CZ90
        };
        for (String profile : profiles) {
            boolean selected = profile.equals(selectedFirmware);
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.HORIZONTAL);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setMinimumHeight(dp(52));
            item.setPadding(dp(14), 0, dp(14), 0);
            item.setBackground(createDropdownItemBackground(selected));

            TextView model = new TextView(this);
            model.setText(profile);
            model.setTextColor(Color.rgb(242, 245, 249));
            model.setTextSize(15);
            model.setTypeface(Typeface.DEFAULT_BOLD);
            item.addView(model, new LinearLayout.LayoutParams(
                    0,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    1f
            ));

            TextView check = new TextView(this);
            check.setText("✓");
            check.setTextColor(selected
                    ? Color.rgb(238, 75, 88)
                    : Color.TRANSPARENT);
            check.setTextSize(18);
            check.setTypeface(Typeface.DEFAULT_BOLD);
            item.addView(check);

            item.setOnClickListener(view -> {
                selectedFirmware = profile;
                updateFirmwareSelector();
                if (firmwarePopup != null) {
                    firmwarePopup.dismiss();
                }
            });
            content.addView(item, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(52)
            ));
        }

        PopupWindow popup = new PopupWindow(
                content,
                firmwareSelector.getWidth(),
                ViewGroup.LayoutParams.WRAP_CONTENT,
                true
        );
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setOutsideTouchable(true);
        popup.setClippingEnabled(true);
        popup.setElevation(dp(14));
        popup.setAnimationStyle(R.style.DropdownPopupAnimation);
        popup.setOnDismissListener(() -> {
            firmwarePopup = null;
        });

        firmwarePopup = popup;
        popup.showAsDropDown(firmwareSelector, 0, dp(6));
    }

    private GradientDrawable createDropdownPopupBackground() {
        GradientDrawable background = new GradientDrawable();
        background.setColor(Color.rgb(17, 20, 27));
        background.setCornerRadius(dp(16));
        background.setStroke(dp(1), Color.rgb(52, 59, 72));
        return background;
    }

    private StateListDrawable createDropdownItemBackground(boolean selected) {
        StateListDrawable states = new StateListDrawable();
        int normalFill = selected
                ? Color.rgb(30, 27, 34)
                : Color.TRANSPARENT;
        int pressedFill = Color.rgb(37, 42, 53);
        int stroke = selected
                ? Color.rgb(116, 54, 65)
                : Color.TRANSPARENT;

        states.addState(
                new int[]{android.R.attr.state_pressed},
                createDropdownItemShape(pressedFill, stroke)
        );
        states.addState(
                new int[]{},
                createDropdownItemShape(normalFill, stroke)
        );
        return states;
    }

    private GradientDrawable createDropdownItemShape(int fill, int stroke) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(12));
        if (stroke != Color.TRANSPARENT) {
            shape.setStroke(dp(1), stroke);
        }
        return shape;
    }

    private void updateFirmwareSelector() {
        if (lightingSection != null) {
            lightingSection.setVisibility(FIRMWARE_MZMIX_V1.equals(selectedFirmware)
                    ? View.VISIBLE : View.GONE);
        }
        boolean voltageVariant = isMzMixProfile();
        boolean hasDis = hasDisFirmwareForSelection();
        boolean v2 = FIRMWARE_MZMIX_V2.equals(selectedFirmware);
        String profile = v2 ? "未测试固件" : "时间电压 V1";
        String operationProfile = operationProfileLabel();
        if (firmwareSelector != null) {
            firmwareSelector.setEnabled(!otaInProgress);
        }
        if (firmwareDropdown != null) {
            firmwareDropdown.setText(selectedFirmware, false);
            firmwareDropdown.setEnabled(!otaInProgress);
        }
        if (operationModelView != null) {
            operationModelView.setText(
                    "当前固件方案 · " + selectedFirmware
                            + "\n以下操作用于恢复所选型号的原厂固件"
            );
        }
        if (disSpeedButton != null) {
            disSpeedButton.setVisibility(View.VISIBLE);
            disSpeedButton.setText(hasDis
                    ? "DIS · " + operationProfile + "\n仅写入速度解锁"
                    : "DIS · 仪表控制器\n暂无固件");
            disSpeedButton.setEnabled(
                    client.isAuthenticated()
                            && hasDis
                            && !otaInProgress
                            && !lightCommandInProgress
            );
        }
        if (disF2zRescueButton != null) {
            disF2zRescueButton.setVisibility(
                    isF2z110Profile() ? View.VISIBLE : View.GONE
            );
            disF2zRescueButton.setEnabled(
                    isF2z110Profile()
                            && client.isAuthenticated()
                            && !otaInProgress
                            && !lightCommandInProgress
            );
        }
        if (disStockButton != null) {
            disStockButton.setText(hasDis
                    ? "DIS · " + operationProfile + "\n恢复原厂固件"
                    : "DIS · 仪表控制器\n暂无固件");
        }
        if (thirdPartyNoticeView != null) {
            thirdPartyNoticeView.setVisibility(
                    isThirdPartySpeedProfile() ? View.VISIBLE : View.GONE
            );
        }
        boolean hasTft = hasTftFirmwareForSelection();
        if (tftStockButton != null) {
            tftStockButton.setText(hasTft
                    ? isF2z110Profile()
                    ? "TFT · 彩屏仪表\n写入临时固件 · v342"
                    : "TFT · 彩屏仪表\n恢复原厂固件 · v341"
                    : "TFT · 彩屏仪表\n暂无固件");
        }
        boolean tftActionsEnabled = hasTft
                && client.isAuthenticated()
                && !otaInProgress
                && !lightCommandInProgress;
        if (tftStockButton != null) {
            tftStockButton.setEnabled(tftActionsEnabled);
        }
        if (disUnlockVoltageButton != null) {
            disUnlockVoltageButton.setVisibility(
                    voltageVariant ? View.VISIBLE : View.GONE
            );
        }
        if (disStockVoltageButton != null) {
            disStockVoltageButton.setVisibility(
                    voltageVariant ? View.VISIBLE : View.GONE
            );
        }
        if (disUnlockVoltageButton != null) {
            disUnlockVoltageButton.setText(
                    "DIS · 显示解锁\nMZMIX2024 · " + profile
            );
        }
        if (disStockVoltageButton != null) {
            disStockVoltageButton.setText(
                    "DIS · 原厂基线\nMZMIX2024 · " + profile
            );
        }
        if (reportView != null) {
            reportView.append("\n\nFIRMWARE PROFILE: " + selectedFirmware);
        }
        boolean pBreathReady = client.isAuthenticated()
                && FIRMWARE_MZMIX_V1.equals(selectedFirmware)
                && !otaInProgress && !lightCommandInProgress;
        if (pBreathColorButton != null) {
            pBreathColorButton.setEnabled(pBreathReady);
        }
        if (runningLightButton != null) {
            runningLightButton.setEnabled(pBreathReady);
        }
        if (powerDiagnosticButton != null) {
            powerDiagnosticButton.setEnabled(pBreathReady);
        }
        if (pBreathFirmwareButton != null) {
            pBreathFirmwareButton.setEnabled(pBreathReady && hasPBreathFirmwareAsset());
        }
        status("已选择 " + selectedFirmware + " 固件");
    }

    private String operationProfileLabel() {
        if (isFz330Profile()) {
            return "FZ330 DIS 61358";
        }
        if (isMmax2Profile()) {
            return "Mmax2 110P v6.4.1";
        }
        if (isMzMix25Profile()) {
            return "MZ MIX 25 v3.1.5";
        }
        if (isMz3Profile()) {
            return "MZ3 30";
        }
        if (isF2z110MaxProfile()) {
            return "F2z 110 Max v2401";
        }
        if (isF2z110Profile()) {
            return "F2z 110 v865";
        }
        if (isCz90Profile()) {
            return "Cz90 DIS v1323";
        }
        return "MZMIX2024";
    }

    private String stockAssetForSelection() {
        if (isFz330Profile()) {
            return FZ330_DIS_STOCK_ASSET;
        }
        if (isMz3Profile()) {
            return MZ3_30_ORIGINAL_ASSET;
        }
        if (isMmax2Profile()) {
            return MMAX2_110P_STOCK_ASSET;
        }
        if (isMzMix25Profile()) {
            return MZMIX25_STOCK_ASSET;
        }
        if (isF2z110MaxProfile()) {
            return F2Z_110MAX_DIS_2401_STOCK_ASSET;
        }
        if (isF2z110Profile()) {
            return F2Z_110_DIS_STOCK_ASSET;
        }
        if (isCz90Profile()) {
            return CZ90_DIS_STOCK_ASSET;
        }
        if (isMzMixProfile()) {
            return DIS_STOCK_ASSET;
        }
        throw new IllegalStateException("不支持的固件型号：" + selectedFirmware);
    }

    private String stockSha256ForSelection() {
        if (isFz330Profile()) {
            return FZ330_DIS_STOCK_SHA256;
        }
        if (isMz3Profile()) {
            return MZ3_30_ORIGINAL_SHA256;
        }
        if (isMmax2Profile()) {
            return MMAX2_110P_STOCK_SHA256;
        }
        if (isMzMix25Profile()) {
            return MZMIX25_STOCK_SHA256;
        }
        if (isF2z110MaxProfile()) {
            return F2Z_110MAX_DIS_2401_STOCK_SHA256;
        }
        if (isF2z110Profile()) {
            return F2Z_110_DIS_STOCK_SHA256;
        }
        if (isCz90Profile()) {
            return CZ90_DIS_STOCK_SHA256;
        }
        if (isMzMixProfile()) {
            return DIS_STOCK_SHA256;
        }
        throw new IllegalStateException("不支持的固件型号：" + selectedFirmware);
    }

    private String speedAssetForSelection() {
        if (isFz330Profile()) {
            return FZ330_DIS_SPEED_ASSET;
        }
        if (isMz3Profile()) {
            return MZ3_30_SPEED_ASSET;
        }
        if (isMmax2Profile()) {
            return MMAX2_110P_SPEED_ASSET;
        }
        if (isMzMix25Profile()) {
            return MZMIX25_SPEED_ASSET;
        }
        if (isF2z110MaxProfile()) {
            return F2Z_110MAX_DIS_2401_SPEED_ASSET;
        }
        if (isF2z110Profile()) {
            return F2Z_110_DIS_SPEED_ASSET;
        }
        if (isCz90Profile()) {
            return CZ90_DIS_SPEED_ASSET;
        }
        if (isMzMixProfile()) {
            return DIS_SPEED_ASSET;
        }
        throw new IllegalStateException("不支持的固件型号：" + selectedFirmware);
    }

    private String speedSha256ForSelection() {
        if (isFz330Profile()) {
            return FZ330_DIS_SPEED_SHA256;
        }
        if (isMz3Profile()) {
            return MZ3_30_SPEED_SHA256;
        }
        if (isMmax2Profile()) {
            return MMAX2_110P_SPEED_SHA256;
        }
        if (isMzMix25Profile()) {
            return MZMIX25_SPEED_SHA256;
        }
        if (isF2z110MaxProfile()) {
            return F2Z_110MAX_DIS_2401_SPEED_SHA256;
        }
        if (isF2z110Profile()) {
            return F2Z_110_DIS_SPEED_SHA256;
        }
        if (isCz90Profile()) {
            return CZ90_DIS_SPEED_SHA256;
        }
        if (isMzMixProfile()) {
            return DIS_SPEED_SHA256;
        }
        throw new IllegalStateException("不支持的固件型号：" + selectedFirmware);
    }

    private int disEncryptedSizeForSelection() {
        if (isFz330Profile()) {
            return FZ330_DIS_ENCRYPTED_SIZE;
        }
        if (isMz3Profile()) {
            return MZ3_30_ENCRYPTED_SIZE;
        }
        if (isMmax2Profile()) {
            return MMAX2_110P_ENCRYPTED_SIZE;
        }
        if (isMzMix25Profile()) {
            return MZMIX25_ENCRYPTED_SIZE;
        }
        if (isF2z110MaxProfile()) {
            return F2Z_110MAX_DIS_2401_ENCRYPTED_SIZE;
        }
        if (isF2z110Profile()) {
            return F2Z_110_DIS_ENCRYPTED_SIZE;
        }
        if (isCz90Profile()) {
            return CZ90_DIS_ENCRYPTED_SIZE;
        }
        if (isMzMixProfile()) {
            return DIS_ENCRYPTED_SIZE;
        }
        throw new IllegalStateException("不支持的固件型号：" + selectedFirmware);
    }

    private String voltageAssetForSelection(boolean stock) {
        if (FIRMWARE_MZMIX_V1.equals(selectedFirmware)) {
            return stock
                    ? DIS_STOCK_VOLTAGE_V1_ASSET
                    : DIS_UNLOCK_VOLTAGE_V1_ASSET;
        }
        if (FIRMWARE_MZMIX_V2.equals(selectedFirmware)) {
            return stock
                    ? DIS_STOCK_VOLTAGE_V2_ASSET
                    : DIS_UNLOCK_VOLTAGE_V2_ASSET;
        }
        throw new IllegalStateException("不支持的固件型号：" + selectedFirmware);
    }

    private String voltageSha256ForSelection(boolean stock) {
        if (FIRMWARE_MZMIX_V1.equals(selectedFirmware)) {
            return stock
                    ? DIS_STOCK_VOLTAGE_V1_SHA256
                    : DIS_UNLOCK_VOLTAGE_V1_SHA256;
        }
        if (FIRMWARE_MZMIX_V2.equals(selectedFirmware)) {
            return stock
                    ? DIS_STOCK_VOLTAGE_V2_SHA256
                    : DIS_UNLOCK_VOLTAGE_V2_SHA256;
        }
        throw new IllegalStateException("不支持的固件型号：" + selectedFirmware);
    }

    private boolean isMzMixProfile() {
        return FIRMWARE_MZMIX_V1.equals(selectedFirmware)
                || FIRMWARE_MZMIX_V2.equals(selectedFirmware);
    }

    private boolean isMz3Profile() {
        return FIRMWARE_MZ3_30.equals(selectedFirmware);
    }

    private boolean isFz330Profile() {
        return FIRMWARE_FZ330.equals(selectedFirmware);
    }

    private boolean isMmax2Profile() {
        return FIRMWARE_MMAX2_110P.equals(selectedFirmware);
    }

    private boolean isMzMix25Profile() {
        return FIRMWARE_MZMIX25.equals(selectedFirmware);
    }

    private boolean isF2z110Profile() {
        return FIRMWARE_F2Z_110.equals(selectedFirmware);
    }

    private boolean isF2z110MaxProfile() {
        return FIRMWARE_F2Z_110MAX.equals(selectedFirmware);
    }

    private boolean isCz90Profile() {
        return FIRMWARE_CZ90.equals(selectedFirmware);
    }

    private boolean isF2zProfile() {
        return isF2z110Profile() || isF2z110MaxProfile();
    }

    private boolean isThirdPartySpeedProfile() {
        return isMmax2Profile() || isMzMix25Profile() || isCz90Profile();
    }

    private boolean hasTftFirmwareForSelection() {
        return isMzMixProfile() || isF2z110Profile();
    }

    private boolean hasDisFirmwareForSelection() {
        return true;
    }

    private String tftAssetForSelection() {
        if (isF2z110Profile()) {
            return F2Z_110_TFT_ASSET;
        }
        if (isMzMixProfile()) {
            return TFT_STOCK_ASSET;
        }
        throw new IllegalStateException("当前固件型号暂无 TFT 固件：" + selectedFirmware);
    }

    private String tftSha256ForSelection() {
        if (isF2z110Profile()) {
            return F2Z_110_TFT_SHA256;
        }
        if (isMzMixProfile()) {
            return TFT_STOCK_SHA256;
        }
        throw new IllegalStateException("当前固件型号暂无 TFT 固件：" + selectedFirmware);
    }

    private int tftEncryptedSizeForSelection() {
        if (isF2z110Profile()) {
            return F2Z_110_TFT_ENCRYPTED_SIZE;
        }
        if (isMzMixProfile()) {
            return TFT_ENCRYPTED_SIZE;
        }
        throw new IllegalStateException("当前固件型号暂无 TFT 固件：" + selectedFirmware);
    }

    private void startScan() {
        startScan(false);
    }

    private void startUnfilteredScan() {
        startScan(true);
    }

    private void startScan(boolean unfiltered) {
        pendingUnfilteredScan = false;
        if (adapter == null) {
            status("此设备没有可用的 BluetoothAdapter。");
            return;
        }
        if (!hasPermissions()) {
            pendingUnfilteredScan = unfiltered;
            requestPermissions(requiredPermissions(), REQUEST_PERMISSIONS);
            return;
        }
        if (!adapter.isEnabled()) {
            status("请先开启系统蓝牙。");
            return;
        }
        if (scanning) {
            status("扫描正在进行，请等待本次扫描结束。");
            return;
        }
        activeScanUnfiltered = unfiltered;
        handler.removeCallbacks(finishScanRunnable);
        scanHits.clear();
        scanning = true;
        scanButton.setEnabled(false);
        unfilteredScanButton.setEnabled(false);
        status(unfiltered
                ? "无过滤扫描中：正在收集全部 BLE 广播…"
                : "扫描中，请让车辆仪表保持通电…");
        ScanSettings settings = new ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build();
        try {
            adapter.getBluetoothLeScanner().startScan(null, settings, scanCallback);
        } catch (SecurityException error) {
            scanning = false;
            activeScanUnfiltered = false;
            scanButton.setEnabled(true);
            unfilteredScanButton.setEnabled(true);
            status("BLE 扫描权限被系统拒绝，请检查蓝牙扫描权限。");
            return;
        }
        handler.postDelayed(finishScanRunnable, 8000);
    }

    private void finishScan() {
        if (!scanning) {
            return;
        }
        boolean unfiltered = activeScanUnfiltered;
        handler.removeCallbacks(finishScanRunnable);
        scanning = false;
        activeScanUnfiltered = false;
        scanButton.setEnabled(true);
        unfilteredScanButton.setEnabled(true);
        try {
            adapter.getBluetoothLeScanner().stopScan(scanCallback);
        } catch (Exception ignored) {
        }
        if (scanHits.isEmpty()) {
            status(unfiltered
                    ? "无过滤扫描未发现任何 BLE 广播，请确认距离、蓝牙和定位服务状态。"
                    : "没有扫描到具名 BLE 车辆。请缩短距离后重试。");
            return;
        }
        List<ScanHit> hits = new ArrayList<>(scanHits.values());
        if (!unfiltered) {
            // NBNavi* is a separate navigation endpoint on the same vehicle. It
            // does not expose the vehicle/BFG GATT layout and must not be selected
            // for the handshake test.
            hits.removeIf(hit -> !hit.isVehicleCandidate());
            if (hits.isEmpty()) {
                status("Only NBNavi/unknown BLE devices were found; no connection was sent.");
                return;
            }
        }
        hits.sort(Comparator.comparingInt((ScanHit hit) -> hit.rssi).reversed());
        if (!unfiltered && hits.size() == 1) {
            status("Target vehicle found; connecting...");
            connect(hits.get(0));
            return;
        }
        String[] labels = new String[hits.size()];
        for (int index = 0; index < hits.size(); index++) {
            ScanHit hit = hits.get(index);
            labels[index] = hit.inventoryLabel();
        }
        status(unfiltered
                ? "无过滤扫描完成，请人工选择 BLE 设备（不会自动连接）。"
                : "扫描完成，请选择车辆。");
        new AlertDialog.Builder(this)
                .setTitle(unfiltered ? "选择 BLE 设备（无过滤）" : "选择 Ninebot 车辆")
                .setItems(labels, (dialog, which) -> connect(hits.get(which)))
                .setNegativeButton("取消", null)
                .show();
    }

    private void connect(ScanHit hit) {
        currentIdentity = null;
        selectedAddress = hit.device.getAddress();
        selectFirmwareForVehicle(hit.advertisedName);
        String modelName = VehicleModelCatalog.displayName(hit.advertisedName);
        if (deviceNameView != null) {
            deviceNameView.setText(
                    modelName != null
                            ? modelName
                            : hit.advertisedName == null || hit.advertisedName.isEmpty()
                            ? "Ninebot 车辆"
                            : hit.advertisedName
            );
        }
        if (deviceMetaView != null) {
            deviceMetaView.setText(
                    (hit.advertisedName == null ? selectedAddress : hit.advertisedName)
                            + " · 正在连接"
            );
        }
        pairButton.setEnabled(false);
        scanButton.setEnabled(false);
        unfilteredScanButton.setEnabled(false);
        disconnectButton.setEnabled(true);
        status("正在连接 "
                + (modelName == null
                ? hit.advertisedName == null ? "(unnamed)" : hit.advertisedName
                : modelName)
                + "…");
        client.connect(hit.device, hit.advertisedName);
    }

    private void selectFirmwareForVehicle(String serial) {
        if (serial == null || serial.length() < 4) {
            return;
        }
        String code = serial.substring(0, 4).toUpperCase(Locale.US);
        String targetProfile = null;
        if ("0WDA".equals(code)) {
            targetProfile = FIRMWARE_MZMIX_V2;
        } else if ("4LDA".equals(code) || "4LDB".equals(code)) {
            targetProfile = FIRMWARE_MZ3_30;
        } else if ("36DC".equals(code)) {
            targetProfile = FIRMWARE_FZ330;
        } else if ("2PDE".equals(code) || "2PDD".equals(code)) {
            // Mz110 (2PDD) is vehicle-tested to flash the MZ MIX 25 stock and
            // speed-unlock firmware, so it shares the same profile.
            targetProfile = FIRMWARE_MZMIX25;
        } else if ("1RDA".equals(code) || "1RDF".equals(code)) {
            targetProfile = FIRMWARE_MMAX2_110P;
        } else if ("0KDK".equals(code)) {
            targetProfile = FIRMWARE_F2Z_110;
        } else if ("0MDA".equals(code)) {
            targetProfile = FIRMWARE_CZ90;
        }
        if (targetProfile != null && !targetProfile.equals(selectedFirmware)) {
            selectedFirmware = targetProfile;
            updateFirmwareSelector();
        }
    }

    private void confirmPairing() {
        if (currentIdentity == null) {
            status("尚未读取到车辆身份。");
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("确认临时配对")
                .setMessage(
                        "配对会更新车辆保存的 BLE 密钥。请在 60 秒内按下车辆按键确认。"
                                + " 本机将使用 Android Keystore 加密保存新密钥。"
                )
                .setPositiveButton("开始配对", (dialog, which) -> executePairing())
                .setNegativeButton("取消", null)
                .show();
    }

    private void executePairing() {
        pairingInProgress = true;
        pairButton.setEnabled(false);
        status("正在准备配对…");
        client.pair(currentIdentity).whenComplete((key16, error) -> runOnUiThread(() -> {
            if (error != null) {
                pairingInProgress = false;
                status("配对失败：" + safeMessage(error));
                pairButton.setEnabled(client.isAuthenticated() ? false : currentIdentity != null);
                return;
            }
            try {
                keyStore.save(clientDeviceAddress(), key16);
                reportView.append("\n\nPairing key: saved with Android Keystore");
            } catch (Exception exception) {
                reportView.append("\n\nPairing key save failed: " + safeMessage(exception));
            }
            pairingInProgress = false;
            status("配对及车辆认证成功。");
        }));
    }

    private void chooseFirmwareFile(boolean tft) {
        if (otaInProgress || lightCommandInProgress) {
            status("已有固件操作正在执行。");
            return;
        }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        try {
            startActivityForResult(
                    intent,
                    tft ? REQUEST_PICK_TFT_FIRMWARE : REQUEST_PICK_DIS_FIRMWARE
            );
        } catch (Exception error) {
            status("无法打开文件选择器：" + safeMessage(error));
        }
    }

    private void loadFirmwareFile(Uri uri, boolean tft) {
        status(tft ? "正在读取 TFT 固件文件…" : "正在读取 DIS 固件文件…");
        new Thread(() -> {
            try {
                String displayName = firmwareDisplayName(uri);
                byte[] firmware = readUriBytes(uri);
                if (firmware.length == 0) {
                    throw new SecurityException("固件文件为空");
                }
                String sha256 = toHex(
                        MessageDigest.getInstance("SHA-256").digest(firmware)
                );
                if (tft && isRemovedTftFirmware(sha256)) {
                    throw new SecurityException("该开机动画固件已被禁用");
                }
                String recommendation = recommendedFirmwareLabel(sha256, tft);
                runOnUiThread(() -> {
                    if (tft) {
                        selectedTftFirmware = firmware;
                        selectedTftFirmwareName = displayName;
                        selectedTftFirmwareSha256 = sha256;
                    } else {
                        selectedDisFirmware = firmware;
                        selectedDisFirmwareName = displayName;
                        selectedDisFirmwareSha256 = sha256;
                    }
                    updateCustomFirmwareInfo();
                    updateConnectionUi(client.isAuthenticated());
                    status("已选择 " + displayName
                            + (recommendation == null
                            ? "（自定义固件）"
                            : "（推荐：" + recommendation + "）"));
                    reportView.append(
                            "\n\n[CUSTOM FW] target=" + (tft ? "TFT 0x23" : "DIS 0x01")
                                    + "\nname=" + displayName
                                    + "\nsize=" + firmware.length
                                    + "\nsha256=" + sha256
                                    + "\nmatch=" + (recommendation == null
                                    ? "custom"
                                    : recommendation)
                    );
                });
            } catch (Exception error) {
                runOnUiThread(() -> status("固件文件读取失败：" + safeMessage(error)));
            }
        }, "firmware-file-loader").start();
    }

    private void confirmSelectedFirmwareOta(boolean tft) {
        if (!client.isAuthenticated()) {
            status("车辆尚未完成 Encryption2 认证。");
            return;
        }
        if (otaInProgress) {
            status("已有固件操作正在执行。");
            return;
        }
        byte[] firmware = tft ? selectedTftFirmware : selectedDisFirmware;
        String name = tft ? selectedTftFirmwareName : selectedDisFirmwareName;
        if (firmware == null) {
            status(tft ? "请先选择 TFT 固件文件。" : "请先选择 DIS 固件文件。");
            return;
        }
        String target = tft ? "TFT 板 0x23" : "DIS 板 0x01";
        new AlertDialog.Builder(this)
                .setTitle("确认写入固件")
                .setMessage(
                        "目标：" + target
                                + "\n文件：" + name
                                + "\n\n写入期间保持车辆上电，不要锁车或断开蓝牙。"
                )
                .setPositiveButton(
                        "继续",
                        (dialog, which) -> showFinalFirmwareConfirmation(
                                target,
                                () -> {
                                    otaInProgress = true;
                                    updateConnectionUi(true);
                                    if (tft) {
                                        startTftOta(firmware, "TFT 固件");
                                    } else {
                                        startDisOta(firmware, "DIS 固件");
                                    }
                                }
                        )
                )
                .setNegativeButton("取消", null)
                .show();
    }

    private void updateCustomFirmwareInfo() {
        String dis = selectedDisFirmware == null
                ? "DIS：未选择"
                : "DIS：" + selectedDisFirmwareName
                + "\n" + describeSelectedFirmware(selectedDisFirmwareSha256, false);
        String tft = selectedTftFirmware == null
                ? "TFT：未选择"
                : "TFT：" + selectedTftFirmwareName
                + "\n" + describeSelectedFirmware(selectedTftFirmwareSha256, true);
        customFirmwareInfo.setText(dis + "\n\n" + tft);
    }

    private static String describeSelectedFirmware(String sha256, boolean tft) {
        String label = recommendedFirmwareLabel(sha256, tft);
        return label == null ? "类型：自定义固件" : "类型：推荐固件（" + label + "）";
    }

    private static String recommendedFirmwareLabel(String sha256, boolean tft) {
        if (sha256 == null) {
            return null;
        }
        String value = sha256.toLowerCase(Locale.US);
        if (tft) {
            switch (value) {
                case "6610f143cc2c11b0ede7815db923e775f0751aea42653995b7eb063c02583bfa":
                    return "TFT 原厂 v341";
                case "65973f1858607d63f0a0f2e98580fcb1f835e1afc5280c5bcfcae788775acfc1":
                    return "F2z 110 TFT v342";
                default:
                    return null;
            }
        }
        switch (value) {
            case FZ330_DIS_STOCK_SHA256:
                return "FZ330 DIS 61358 原厂";
            case FZ330_DIS_SPEED_SHA256:
                return "FZ330 DIS 61358 解速 v4";
            case "7b1fe3e991e46bd17ae0f5bfd817efcaa00b94a4c895b58752c1e3742321e6f5":
                return "DIS 原厂 v601";
            case "896707acff852ba2c8902ad6c9b424690130e72b3b2f5094ea0f0b3939b99973":
                return "DIS 速度解锁固件";
            case "406b2d3bc67ca73159d2308975d3db827d80671427859fbf133c3147034d803a":
                return "DIS 原厂 + 时间电压 V1";
            case "aa3f4c55aab061a9b5f76fc685369572c4e5a19d352325501c93997c66763260":
                return "DIS 显示解锁 + 时间电压 V1";
            case "9374be930b5c176270a3c2e0001a9fbfe8b1ac5095c890a1db170822beaf23e5":
                return "DIS 原厂 + 时间电压 V2";
            case "eefcb3c7a4a13f295e041a79b0ff09ac0cc434e37a0f8db7102446c5ae1c74dc":
                return "DIS 显示解锁 + 时间电压 V2";
            case "412b037f2ddc043316cfb90625535be7cca685c630ff4b65d0d29f38c536d28c":
                return "Mmax2 110P v6.4.1 原厂";
            case "0e463517e5e06d547525681e459807b21bc81496dd5c38d7d322e5e330a82641":
                return "Mmax2 110P v6.4.1 第三方解速";
            case "10c06f9fb2fafeeefa9d6b5b5f2a23a571afa5b0392d961de9343c7299b835fe":
                return "MZ MIX 25 v3.1.5 原厂";
            case "c0023c8fbddc0ad9cc258203511becc8228633adf437f8a322c0b1369bc519bc":
                return "MZ MIX 25 v3.1.5 第三方解速";
            case "d75f06bab03a5d5c774066b00f5dfb3878c66dee5dfe8e1d795459dbad4740f2":
                return "F2z 110 Max DIS 2401 原厂";
            case "30f8b20f906e0fbe3b8988970099cb7aa4873ebe4c53358f57671ee8e0fb37e0":
                return "F2z 110 Max DIS 2401 解速";
            case CZ90_DIS_STOCK_SHA256:
                return "Cz90 DIS v1323 原厂";
            case CZ90_DIS_SPEED_SHA256:
                return "Cz90 DIS v1323 显示解锁（第三方）";
            default:
                return null;
        }
    }

    private static boolean isRemovedTftFirmware(String sha256) {
        String value = sha256.toLowerCase(Locale.US);
        return value.equals("118da1b5c89878569c3b4229da0189fb0aa76cfa2024732cd48f87e06ab3772b")
                || value.equals("307c516bbffe4619661948175d943a4b8e32e494b2f229700e60fc4a478266c9")
                || value.equals("f5c44dda8567b282472304ea97029e3a687de30df9f527a8e92e6b085e040389");
    }

    private String firmwareDisplayName(Uri uri) {
        try (Cursor cursor = getContentResolver().query(
                uri,
                new String[]{OpenableColumns.DISPLAY_NAME},
                null,
                null,
                null
        )) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) {
                    String value = cursor.getString(index);
                    if (value != null && !value.isEmpty()) {
                        return value;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        String fallback = uri.getLastPathSegment();
        return fallback == null ? "firmware.bin" : fallback;
    }

    private byte[] readUriBytes(Uri uri) throws IOException {
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            if (input == null) {
                throw new IOException("无法打开所选文件");
            }
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = input.read(buffer)) != -1) {
                if (read == 0) {
                    continue;
                }
                output.write(buffer, 0, read);
            }
            return output.toByteArray();
        }
    }

    private void showFinalFirmwareConfirmation(String target, Runnable writeAction) {
        new AlertDialog.Builder(this)
                .setTitle("二次确认")
                .setMessage(
                        "即将向 " + target + " 写入固件。\n\n"
                                + "再次确认继续写入。"
                )
                .setPositiveButton("确认写入", (dialog, which) -> writeAction.run())
                .setNegativeButton("取消", null)
                .show();
    }

    private void confirmDisStockOta() {
        if (!hasDisFirmwareForSelection()) {
            status("当前固件型号暂无 DIS 固件。");
            return;
        }
        if (!client.isAuthenticated()) {
            status("车辆尚未完成 Encryption2 认证。");
            return;
        }
        if (otaInProgress) {
            status("已有固件操作正在执行。");
            return;
        }
        String message = "目标：DIS 板 0x01\n\n"
                + "写入期间保持车辆上电，不要锁车或断开蓝牙。";
        new AlertDialog.Builder(this)
                .setTitle("确认恢复固件")
                .setMessage(message)
                .setPositiveButton(
                        "继续",
                        (dialog, which) -> showFinalFirmwareConfirmation(
                                "DIS 板 0x01",
                                () -> executeDisOta(true, false)
                        )
                )
                .setNegativeButton("取消", null)
                .show();
    }

    private void confirmF2zRescueOta() {
        if (!isF2z110Profile()) {
            status("F2Z救砖固件仅用于 F2z 110。");
            return;
        }
        if (!client.isAuthenticated()) {
            status("车辆尚未完成 Encryption2 认证。");
            return;
        }
        if (otaInProgress) {
            status("已有固件操作正在执行。");
            return;
        }
        String message = "目标：DIS 板 0x01\n\n"
                + "仅用于 F2Z 被 MZ2024 DIS 引导层拒绝 raw F2ZVCU 的情况。\n"
                + "救砖包外层为 RAW MZMIXVC1，内部 F2Z v865 载荷保持不变。\n\n"
                + "写入期间保持车辆上电，不要锁车或断开蓝牙。";
        new AlertDialog.Builder(this)
                .setTitle("确认写入 F2Z救砖固件")
                .setMessage(message)
                .setPositiveButton(
                        "继续",
                        (dialog, which) -> showFinalFirmwareConfirmation(
                                "DIS 板 0x01",
                                () -> loadAndStartDisOta(
                                        F2Z_110_DIS_RESCUE_ASSET,
                                        F2Z_110_DIS_RESCUE_SHA256,
                                        "F2Z救砖固件",
                                        F2Z_110_DIS_ENCRYPTED_SIZE
                                )
                        )
                )
                .setNegativeButton("取消", null)
                .show();
    }

    private void confirmDisSpeedOta() {
        if (!hasDisFirmwareForSelection()) {
            status("当前固件型号暂无 DIS 固件。");
            return;
        }
        if (!client.isAuthenticated()) {
            status("车辆尚未完成 Encryption2 认证。");
            return;
        }
        if (otaInProgress) {
            status("已有固件操作正在执行。");
            return;
        }
        String message = "目标：DIS 板 0x01\n\n"
                + "此固件只解除仪表速度显示上限，"
                + "不包含时间电压、灯条或其他显示修改。\n\n"
                + "写入期间保持车辆上电，不要锁车或断开蓝牙。";
        new AlertDialog.Builder(this)
                .setTitle("确认写入速度解锁固件")
                .setMessage(message)
                .setPositiveButton(
                        "继续",
                        (dialog, which) -> showFinalFirmwareConfirmation(
                                "DIS 板 0x01",
                                () -> loadAndStartDisOta(
                                        speedAssetForSelection(),
                                        speedSha256ForSelection(),
                                        selectedFirmware + " 速度解锁固件",
                                        disEncryptedSizeForSelection()
                                )
                        )
                )
                .setNegativeButton("取消", null)
                .show();
    }

    private void confirmDisVoltageOta(boolean stock) {
        if (!client.isAuthenticated()) {
            status("车辆尚未完成 Encryption2 认证。");
            return;
        }
        if (otaInProgress) {
            status("已有固件操作正在执行。");
            return;
        }
        String title = stock ? "确认恢复固件" : "确认写入固件";
        String message = "目标：DIS 板 0x01\n\n"
                + "写入期间保持车辆上电，不要锁车或断开蓝牙。";
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(
                        "继续",
                        (dialog, which) -> showFinalFirmwareConfirmation(
                                "DIS 板 0x01",
                                () -> executeDisOta(stock, true)
                        )
                )
                .setNegativeButton("取消", null)
                .show();
    }

    private void executeDisOta(boolean stock, boolean voltage) {
        otaInProgress = true;
        updateConnectionUi(true);
        String asset;
        String expectedSha256;
        try {
            if (voltage) {
                asset = voltageAssetForSelection(stock);
                expectedSha256 = voltageSha256ForSelection(stock);
            } else {
                asset = stockAssetForSelection();
                expectedSha256 = stockSha256ForSelection();
            }
        } catch (IllegalStateException error) {
            otaInProgress = false;
            updateConnectionUi(client.isAuthenticated());
            status(error.getMessage());
            return;
        }
        String kind = voltage ? "DIS 时间电压固件" : "DIS 原厂固件";
        loadAndStartDisOta(
                asset,
                expectedSha256,
                kind,
                disEncryptedSizeForSelection()
        );
    }

    private void loadAndStartDisOta(
            String asset,
            String expectedSha256,
            String kind,
            int expectedSize
    ) {
        otaInProgress = true;
        updateConnectionUi(true);
        status("正在读取并校验内置 DIS " + kind + " 固件…");
        reportView.append("\n\n[DIS OTA] loading " + kind);
        new Thread(() -> {
            try {
                byte[] firmware = readAsset(asset);
                if (firmware.length != expectedSize) {
                    throw new SecurityException("内置 DIS 固件大小不正确");
                }
                String sha256 = toHex(
                        MessageDigest.getInstance("SHA-256").digest(firmware)
                );
                if (!expectedSha256.equalsIgnoreCase(sha256)) {
                    throw new SecurityException("内置 DIS 固件 SHA-256 不匹配");
                }
                runOnUiThread(() -> startDisOta(firmware, kind));
            } catch (Exception error) {
                runOnUiThread(() -> finishDisOtaWithError(error));
            }
        }, "dis-ota-loader").start();
    }

    private void startDisOta(byte[] firmware, String kind) {
        showOtaProgress(kind + ".bin", firmware.length);
        status("DIS OTA：" + kind + "，准备 IAP BEGIN…");
        reportView.append(
                "\n[DIS OTA] firmware verified\n"
                        + "kind=" + kind + "\n"
                        + "profile=" + selectedFirmware + "\n"
                        + "size=" + firmware.length + "\n"
                        + "target=0x01\n"
                        + "trans_mode=1"
        );
        client.startDisOta(firmware, new VehicleBleClient.DisOtaListener() {
            @Override
            public void onStage(String message) {
                runOnUiThread(() -> {
                    status(message);
                    reportView.append("\n[DIS OTA] " + message);
                });
            }

            @Override
            public void onProgress(int percent, int packetIndex, int packetCount) {
                runOnUiThread(() -> {
                    updateOtaProgress(
                            "DIS OTA",
                            percent,
                            packetIndex,
                            packetCount
                    );
                    status(
                            "DIS OTA " + percent + "%  ("
                                    + packetIndex + "/" + packetCount + ")"
                    );
                });
            }
        }).whenComplete((unused, error) -> runOnUiThread(() -> {
            if (error == null) {
                otaInProgress = false;
                updateConnectionUi(client.isAuthenticated());
                finishOtaProgress(true, "完成 · IAP CRC 已通过");
                status("DIS OTA 完成：IAP CRC 已通过。");
                reportView.append("\n[DIS OTA] completed: " + kind);
            } else {
                finishDisOtaWithError(error);
            }
        }));
    }

    private void finishDisOtaWithError(Throwable error) {
        otaInProgress = false;
        updateConnectionUi(client.isAuthenticated());
        Throwable cause = error;
        while (cause.getCause() != null) {
            cause = cause.getCause();
        }
        String message = cause.getMessage() == null
                ? cause.getClass().getSimpleName()
                : cause.getMessage();
        finishOtaProgress(false, "失败 · " + message);
        status("DIS OTA 失败：" + message);
        reportView.append("\n[DIS OTA] failed: " + message);
    }

    private void confirmPBreathFirmwareOta() {
        if (!FIRMWARE_MZMIX_V1.equals(selectedFirmware)) {
            status("独立灯效固件仅适用于 MZMIX2024 DIS v601。");
            return;
        }
        if (!client.isAuthenticated() || otaInProgress || lightCommandInProgress) {
            status("请先完成车辆认证并等待当前操作结束。");
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("写入灯效固件 v6")
                .setMessage(
                        "MZMIX2024 / ACM32F403 / DIS v601\n\n"
                                + "P 档、行车灯调色与功率爆闪；设置和峰值仅本次开机有效。\n"
                                + "请确认本车仪表型号一致。"
                )
                .setPositiveButton("写入 DIS", (dialog, which) -> loadAndStartDisOta(
                        PBreathFirmware.ASSET,
                        PBreathFirmware.SHA256,
                        "DIS P 档 / 行车灯独立灯效",
                        PBreathFirmware.SIZE
                ))
                .setNegativeButton("取消", null)
                .show();
    }

    private void showLightingPicker(int zone) {
        if (!FIRMWARE_MZMIX_V1.equals(selectedFirmware)) {
            status("请先选择 MZMIX2024 固件方案。");
            return;
        }
        if (!client.isAuthenticated() || otaInProgress || lightCommandInProgress) {
            status("请先完成车辆认证并等待当前操作结束。");
            return;
        }
        lightCommandInProgress = true;
        updateConnectionUi(true);
        status("正在读取灯效配置…");
        client.readLighting().whenComplete((settings, error) -> runOnUiThread(() -> {
            lightCommandInProgress = false;
            updateConnectionUi(client.isAuthenticated());
            if (error != null) {
                Throwable cause = error;
                while (cause.getCause() != null) cause = cause.getCause();
                String detail = cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
                status("读取灯效失败：" + detail + "。请确认已写入配套灯效固件。");
                return;
            }
            if (isFinishing() || isDestroyed() || !client.isAuthenticated()) return;
            lastLighting[LightingProtocol.PARKING] = settings.parking;
            lastLighting[LightingProtocol.RUNNING] = settings.running;
            status("灯效配置已读取。");
            LightingEditorDialog.Actions actions = new LightingEditorDialog.Actions() {
                @Override public void openPowerPeak() { showPowerPeak(); }
                @Override
                public java.util.concurrent.CompletableFuture<LightingProtocol.Settings> applyBase(
                        LightingProtocol.State setting) {
                    lightCommandInProgress = true;
                    updateConnectionUi(true);
                    java.util.concurrent.CompletableFuture<LightingProtocol.Settings> request = client.setLighting(setting);
                    request.whenComplete((reply, failure) -> runOnUiThread(() -> {
                        lightCommandInProgress = false;
                        if (failure == null) {
                            lastLighting[LightingProtocol.PARKING] = reply.parking;
                            lastLighting[LightingProtocol.RUNNING] = reply.running;
                            status(LightingProtocol.zoneName(zone) + "普通灯效已收到固件回执。");
                        }
                        updateConnectionUi(client.isAuthenticated());
                    }));
                    return request;
                }

            };
            new LightingEditorDialog(this, zone, settings.state(zone), actions).show();
        }));
    }

    private void showPowerDiagnostic() {
        if (!FIRMWARE_MZMIX_V1.equals(selectedFirmware)) {
            status("请先选择 MZMIX2024 固件方案。");
            return;
        }
        if (!client.isAuthenticated() || otaInProgress || lightCommandInProgress || client.isOtaInProgress()) {
            status("请先完成车辆认证并等待当前操作结束。");
            return;
        }
        if (powerDiagnosticDialog != null || powerPeakDialog != null) return;
        PowerDiagnosticDialog dialog = new PowerDiagnosticDialog(this, () -> {
            lightCommandInProgress = true;
            updateConnectionUi(client.isAuthenticated());
            java.util.concurrent.CompletableFuture<PowerDiagnosticProtocol.Sample> request = client.readPowerDiagnostic();
            request.whenComplete((reply, failure) -> runOnUiThread(() -> {
                lightCommandInProgress = false;
                if (!isFinishing() && !isDestroyed()) updateConnectionUi(client.isAuthenticated());
            }));
            return request;
        });
        powerDiagnosticDialog = dialog;
        dialog.setOnDismissListener(closed -> {
            if (powerDiagnosticDialog == dialog) powerDiagnosticDialog = null;
        });
        dialog.show();
    }

    private void closePowerDiagnostic() {
        PowerDiagnosticDialog dialog = powerDiagnosticDialog;
        powerDiagnosticDialog = null;
        if (dialog != null) dialog.dismiss();
    }

    private void showPowerPeak() {
        if (!FIRMWARE_MZMIX_V1.equals(selectedFirmware) || !client.isAuthenticated()
                || otaInProgress || lightCommandInProgress || client.isOtaInProgress()) {
            status("请先完成车辆认证并等待当前操作结束。");
            return;
        }
        if (powerPeakDialog != null || powerDiagnosticDialog != null) return;
        final long openEpoch = ++powerPeakOpenEpoch;
        lightCommandInProgress = true;
        updateConnectionUi(true);
        status("正在读取功率峰值与爆闪规则…");
        client.readPowerPeak().whenComplete((initial, error) -> runOnUiThread(() -> {
            lightCommandInProgress = false;
            if (isFinishing() || isDestroyed() || openEpoch != powerPeakOpenEpoch) return;
            updateConnectionUi(client.isAuthenticated());
            if (error != null) {
                status("未读取到 F5 功率峰值回执，请确认已写入配套 v6 固件。");
                return;
            }
            if (!client.isAuthenticated()) return;
            PowerPeakDialog dialog = new PowerPeakDialog(this, initial, new PowerPeakDialog.Actions() {
                public java.util.concurrent.CompletableFuture<PowerPeakProtocol.Snapshot> read() {
                    return trackPowerPeak(client.readPowerPeak());
                }
                public java.util.concurrent.CompletableFuture<PowerPeakProtocol.Snapshot> apply(PowerPeakProtocol.Settings value) {
                    return trackPowerPeak(client.setPowerPeak(value));
                }
                public java.util.concurrent.CompletableFuture<PowerPeakProtocol.Snapshot> clearPeak() {
                    return trackPowerPeak(client.clearPowerPeak());
                }
            });
            powerPeakDialog = dialog;
            dialog.setOnDismissListener(closed -> { if (powerPeakDialog == dialog) powerPeakDialog = null; });
            dialog.show();
        }));
    }

    private java.util.concurrent.CompletableFuture<PowerPeakProtocol.Snapshot> trackPowerPeak(
            java.util.concurrent.CompletableFuture<PowerPeakProtocol.Snapshot> request) {
        lightCommandInProgress = true;
        updateConnectionUi(client.isAuthenticated());
        request.whenComplete((reply, failure) -> runOnUiThread(() -> {
            lightCommandInProgress = false;
            if (!isFinishing() && !isDestroyed()) updateConnectionUi(client.isAuthenticated());
        }));
        return request;
    }

    private void closePowerPeak() {
        powerPeakOpenEpoch++;
        PowerPeakDialog dialog = powerPeakDialog;
        powerPeakDialog = null;
        if (dialog != null) dialog.dismiss();
    }

    private void runLightingCommand(int zone, LightingProtocol.State setting, boolean reset) {
        if (!FIRMWARE_MZMIX_V1.equals(selectedFirmware)) {
            status("请先选择 MZMIX2024 固件方案。");
            return;
        }
        if (!client.isAuthenticated() || otaInProgress || lightCommandInProgress) {
            status("请先完成车辆认证并等待当前操作结束。");
            return;
        }
        lightCommandInProgress = true;
        updateConnectionUi(true);
        String name = LightingProtocol.zoneName(zone);
        String action = reset ? "恢复默认" : setting == null ? "读取当前设置" : "设置模式与颜色";
        status(name + "：正在" + action + "…");
        reportView.append("\n\n[DIS Lighting] " + name + " " + action);
        java.util.concurrent.CompletableFuture<LightingProtocol.Settings> request = reset
                ? client.resetLighting(zone) : setting == null
                ? client.readLighting() : client.setLighting(setting);
        request.whenComplete((settings, error) -> runOnUiThread(() -> {
            lightCommandInProgress = false;
            updateConnectionUi(client.isAuthenticated());
            if (error == null) {
                lastLighting[LightingProtocol.PARKING] = settings.parking;
                lastLighting[LightingProtocol.RUNNING] = settings.running;
                LightingProtocol.State state = settings.state(zone);
                String summary = LightingProtocol.modeName(state.mode) + " "
                        + String.format(Locale.US, "#%06X", state.rgb() & 0xFFFFFF);
                status(name + " " + summary + "：固件已回执。");
                reportView.append("\n[DIS Lighting] " + name + "固件已回执 " + summary
                        + "；设置断电或复位后恢复默认。");
            } else {
                Throwable cause = error;
                while (cause.getCause() != null) {
                    cause = cause.getCause();
                }
                String message = cause.getMessage() == null
                        ? cause.getClass().getSimpleName() : cause.getMessage();
                if (cause instanceof java.util.concurrent.TimeoutException) {
                    message = "未收到兼容固件回执；请确认已写入本页配套灯效 / 功率峰值 v6 固件。";
                }
                status(name + "操作失败：" + message);
                reportView.append("\n[DIS Lighting] 失败：" + message);
            }
        }));
    }

    private void showHandleLightColorPicker() {
        if (!client.isAuthenticated() || otaInProgress || lightCommandInProgress) {
            status("请先认证车辆并等待当前操作完成。");
            return;
        }
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(20), dp(18), dp(20), dp(16));
        panel.setBackground(LightingColorPanel.background(0xFF0D131E, 0xFF344057, dp(24)));
        TextView title = new TextView(this);
        title.setText("两侧 RGB · 颜色工作室");
        title.setTextColor(0xFFF2F6FF);
        title.setTextSize(20);
        title.setTypeface(null, Typeface.BOLD);
        title.setPadding(0, 0, 0, dp(16));
        panel.addView(title);
        LightingColorPanel colors = new LightingColorPanel(this, lastHandleLightColor);
        panel.addView(colors);
        Button send = createActionButton("发送到两侧灯条", true);
        Button close = createActionButton("取消", false);
        addAction(panel, send, 4);
        addAction(panel, close, 0);
        close.setOnClickListener(v -> dialog.dismiss());
        send.setOnClickListener(v -> {
            try {
                int selected = colors.selectedColor();
                dialog.dismiss();
                sendHandleLightColor(selected);
            } catch (IllegalArgumentException ignored) { }
        });
        ScrollView scroll = new ScrollView(this);
        scroll.addView(panel);
        dialog.setContentView(scroll);
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setLayout(Math.min(getResources().getDisplayMetrics().widthPixels - dp(24), dp(480)),
                    WindowManager.LayoutParams.WRAP_CONTENT);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
    }

    private void updateColorPreview(TextView preview, int color) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(color);
        background.setCornerRadius(dp(14));
        background.setStroke(dp(1), Color.rgb(91, 99, 114));
        preview.setBackground(background);
        preview.setTextColor(isLightColor(color)
                ? Color.rgb(20, 22, 28)
                : Color.WHITE);
        preview.setText(String.format(Locale.US, "#%06X", color & 0xFFFFFF));
    }

    private void sendHandleLightColor(int color) {
        if (!client.isAuthenticated()) {
            status("车辆尚未完成 Encryption2 认证。");
            return;
        }
        if (otaInProgress || lightCommandInProgress) {
            status("已有固件或灯条操作正在执行。");
            return;
        }

        int red = Color.red(color);
        int green = Color.green(color);
        int blue = Color.blue(color);
        int white = (color & 0xFFFFFF) == 0xFFFFFF ? 255 : 0;
        byte[] lightRgb = new byte[]{
                (byte) red,
                (byte) green,
                (byte) blue,
                (byte) white
        };
        lastHandleLightColor = color;

        lightCommandInProgress = true;
        updateConnectionUi(true);
        String hex = String.format(Locale.US, "#%06X", color & 0xFFFFFF);
        status("正在将两侧 RGB 灯条设为 " + hex + "…");
        reportView.append(
                "\n\n[RGB] handle light = " + hex + "\n"
                        + "[RGB] RGB1 index=142 bytes=" + toHexSpaced(lightRgb) + "\n"
                        + "[RGB] RGB2 index=157 bytes=" + toHexSpaced(lightRgb)
        );
        client.setHandleRgbColors(lightRgb, lightRgb.clone())
                .whenComplete((unused, error) -> runOnUiThread(() -> {
                    lightCommandInProgress = false;
                    updateConnectionUi(client.isAuthenticated());
                    if (error == null) {
                        status(hex + " 灯条指令已发送；请观察仪表两侧 RGB 灯条。");
                        reportView.append("\n[RGB] sent successfully");
                    } else {
                        Throwable cause = error;
                        while (cause.getCause() != null) {
                            cause = cause.getCause();
                        }
                        String message = cause.getMessage() == null
                                ? cause.getClass().getSimpleName()
                                : cause.getMessage();
                        status("RGB 灯条写入失败：" + message);
                        reportView.append("\n[RGB] failed: " + message);
                    }
                }));
    }

    private static boolean isLightColor(int color) {
        double luminance = (
                Color.red(color) * 0.2126
                        + Color.green(color) * 0.7152
                        + Color.blue(color) * 0.0722
        ) / 255.0;
        return luminance > 0.58;
    }

    private static String toHexSpaced(byte[] data) {
        StringBuilder builder = new StringBuilder(data.length * 3);
        for (byte value : data) {
            if (builder.length() > 0) {
                builder.append(' ');
            }
            builder.append(String.format(Locale.US, "%02X", value & 0xFF));
        }
        return builder.toString();
    }

    private void confirmTftOta() {
        if (!hasTftFirmwareForSelection()) {
            status("当前固件型号暂无 TFT 固件。");
            return;
        }
        if (!client.isAuthenticated()) {
            status("车辆尚未完成 Encryption2 认证。");
            return;
        }
        if (otaInProgress) {
            status("已有固件操作正在执行。");
            return;
        }
        String message = "目标：TFT 板 0x23\n\n"
                + "写入期间保持车辆上电，不要锁车或断开蓝牙。";
        new AlertDialog.Builder(this)
                .setTitle("确认恢复固件")
                .setMessage(message)
                .setPositiveButton(
                        "继续",
                        (dialog, which) -> showFinalFirmwareConfirmation(
                                "TFT 板 0x23",
                                this::executeTftOta
                        )
                )
                .setNegativeButton("取消", null)
                .show();
    }

    private void executeTftOta() {
        executeTftOta(
                tftAssetForSelection(),
                tftSha256ForSelection(),
                isF2z110Profile() ? "F2z 110 TFT v342 临时固件" : "TFT 原厂固件",
                tftEncryptedSizeForSelection()
        );
    }

    private void executeTftOta(
            String asset,
            String expectedSha256,
            String kind,
            int expectedSize
    ) {
        otaInProgress = true;
        updateConnectionUi(true);
        status("正在读取并校验内置 " + kind + " 固件…");
        reportView.append("\n\n[TFT OTA] loading " + kind);
        new Thread(() -> {
            try {
                byte[] firmware = readAsset(asset);
                if (firmware.length != expectedSize) {
                    throw new SecurityException("内置 TFT 固件大小不正确");
                }
                String sha256 = toHex(
                        MessageDigest.getInstance("SHA-256").digest(firmware)
                );
                if (!expectedSha256.equalsIgnoreCase(sha256)) {
                    throw new SecurityException("内置 TFT 固件 SHA-256 不匹配");
                }
                runOnUiThread(() -> startTftOta(firmware, kind));
            } catch (Exception error) {
                runOnUiThread(() -> finishTftOtaWithError(error));
            }
        }, "tft-ota-loader").start();
    }

    private void startTftOta(byte[] firmware, String kind) {
        showOtaProgress(kind + ".bin", firmware.length);
        status("TFT OTA：" + kind + "，准备 IAP BEGIN…");
        reportView.append(
                "\n[TFT OTA] firmware verified\n"
                        + "kind=" + kind + "\n"
                        + "size=" + firmware.length + "\n"
                        + "target=0x23\n"
                        + "trans_mode=5"
        );
        client.startTftOta(firmware, new VehicleBleClient.TftOtaListener() {
            @Override
            public void onStage(String message) {
                runOnUiThread(() -> {
                    status(message);
                    reportView.append("\n[TFT OTA] " + message);
                });
            }

            @Override
            public void onProgress(int percent, int packetIndex, int packetCount) {
                runOnUiThread(() -> {
                    updateOtaProgress(
                            "TFT OTA",
                            percent,
                            packetIndex,
                            packetCount
                    );
                    status(
                            "TFT OTA " + percent + "%  ("
                                    + packetIndex + "/" + packetCount + ")"
                    );
                });
            }
        }).whenComplete((unused, error) -> runOnUiThread(() -> {
            if (error == null) {
                otaInProgress = false;
                updateConnectionUi(client.isAuthenticated());
                finishOtaProgress(true, "完成 · IAP RESET 已发送");
                status("TFT OTA 完成，IAP RESET 已发送。");
                reportView.append("\n[TFT OTA] completed: " + kind);
            } else {
                finishTftOtaWithError(error);
            }
        }));
    }

    private void finishTftOtaWithError(Throwable error) {
        otaInProgress = false;
        updateConnectionUi(client.isAuthenticated());
        Throwable cause = error;
        while (cause.getCause() != null) {
            cause = cause.getCause();
        }
        String message = cause.getMessage() == null
                ? cause.getClass().getSimpleName()
                : cause.getMessage();
        finishOtaProgress(false, "失败 · " + message);
        status("TFT OTA 失败：" + message);
        reportView.append("\n[TFT OTA] failed: " + message);
    }

    private byte[] readAsset(String name) throws IOException {
        try (InputStream input = getAssets().open(name)) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = input.read(buffer)) >= 0) {
                output.write(buffer, 0, read);
            }
            return output.toByteArray();
        }
    }

    private static String toHex(byte[] data) {
        StringBuilder builder = new StringBuilder(data.length * 2);
        for (byte value : data) {
            builder.append(String.format(Locale.US, "%02x", value & 0xFF));
        }
        return builder.toString();
    }

    private String clientDeviceAddress() {
        return selectedAddress == null ? "unknown-device" : selectedAddress;
    }

    private String selectedAddress;

    @Override
    public void onStatus(String message) {
        runOnUiThread(() -> status(message));
    }

    @Override
    public void onLog(String message) {
        runOnUiThread(() -> reportView.append("\n" + message));
    }

    @Override
    public void onIdentity(VehicleBleClient.Identity identity) {
        runOnUiThread(() -> {
            currentIdentity = identity;
            updateConnectionUi(true);
            reportView.append(
                    "\n\nVehicle identity\n"
                            + "serial=" + client.maskedSerial() + "\n"
                            + "saved_key_on_vehicle=" + identity.savedKey + "\n"
                            + "auth_param_length=" + identity.authParameter.length
            );
            if (pairingInProgress) {
                status("已重新读取车辆身份，继续等待配对确认…");
                return;
            }
            if (identity.savedKey) {
                status("车辆已有 BLE 密码；请使用临时配对重新认证。");
            } else {
                status("车辆尚未保存 BLE 密码；请点击“开始临时配对”。");
            }
            pairButton.setEnabled(true);
        });
    }

    @Override
    public void onAuthenticated() {
        runOnUiThread(() -> {
            pairingInProgress = false;
            pairButton.setEnabled(false);
            updateConnectionUi(true);
            status("车辆认证成功，可以写入仪表固件。");
            reportView.append(
                    "\n\nAUTHENTICATION: OK\n[DIS OTA / ROLLBACK] READY"
                            + "\n[TFT OTA / ROLLBACK] READY"
            );
        });
    }

    @Override
    public void onDisconnected(String reason) {
        runOnUiThread(() -> {
            if (powerDiagnosticDialog != null) powerDiagnosticDialog.connectionStopped(reason);
            if (powerPeakDialog != null) powerPeakDialog.connectionStopped(reason);
            otaInProgress = false;
            updateConnectionUi(false);
            status(reason);
        });
    }

    private void updateConnectionUi(boolean connected) {
        boolean authenticated = connected && client.isAuthenticated();
        renderConnectionPill(connected, authenticated);
        if (statusDotView != null) {
            statusDotView.setTextColor(connected
                    ? Color.rgb(238, 75, 88)
                    : Color.rgb(91, 99, 114));
        }
        if (operationStateView != null && !otaInProgress) {
            operationStateView.setText(authenticated
                    ? "可操作 · 已握手"
                    : connected
                    ? "已连接 · 等待握手"
                    : "等待连接车辆");
        }
        if (deviceNameView != null
                && ("等待选择车辆".contentEquals(deviceNameView.getText())
                || !connected)) {
            deviceNameView.setText(connected ? "Ninebot 车辆" : "等待选择车辆");
        }
        if (deviceMetaView != null) {
            if (authenticated) {
                deviceMetaView.setText(
                        "SN " + client.maskedSerial() + " · BLE 已认证"
                );
            } else if (connected) {
                deviceMetaView.setText("BLE 已连接 · 正在读取车辆身份");
            } else {
                deviceMetaView.setText("扫描后显示车辆信息");
            }
        }
        boolean canScan = !connected
                && !otaInProgress
                && !lightCommandInProgress
                && !scanning;
        scanButton.setEnabled(canScan);
        unfilteredScanButton.setEnabled(canScan);
        disconnectButton.setEnabled(connected);
        boolean pBreathReady = connected
                && client.isAuthenticated()
                && FIRMWARE_MZMIX_V1.equals(selectedFirmware)
                && !otaInProgress
                && !lightCommandInProgress;
        pBreathColorButton.setEnabled(pBreathReady);
        runningLightButton.setEnabled(pBreathReady);
        powerDiagnosticButton.setEnabled(pBreathReady);
        pBreathFirmwareButton.setEnabled(
                pBreathReady && hasPBreathFirmwareAsset()
        );
        firmwareSelector.setEnabled(!otaInProgress && !lightCommandInProgress);
        firmwareDropdown.setEnabled(!otaInProgress && !lightCommandInProgress);
        disStockButton.setEnabled(
                connected
                        && client.isAuthenticated()
                        && hasDisFirmwareForSelection()
                        && !otaInProgress
                        && !lightCommandInProgress
        );
        disSpeedButton.setEnabled(
                connected
                        && client.isAuthenticated()
                        && hasDisFirmwareForSelection()
                        && !otaInProgress
                        && !lightCommandInProgress
        );
        disF2zRescueButton.setEnabled(
                connected
                        && client.isAuthenticated()
                        && isF2z110Profile()
                        && !otaInProgress
                        && !lightCommandInProgress
        );
        disUnlockVoltageButton.setEnabled(
                connected && client.isAuthenticated() && !otaInProgress && !lightCommandInProgress
        );
        disStockVoltageButton.setEnabled(
                connected && client.isAuthenticated() && !otaInProgress && !lightCommandInProgress
        );
        tftStockButton.setEnabled(
                connected
                        && client.isAuthenticated()
                        && hasTftFirmwareForSelection()
                        && !otaInProgress
                        && !lightCommandInProgress
        );
        selectDisFirmwareButton.setEnabled(
                connected && client.isAuthenticated() && !otaInProgress && !lightCommandInProgress
        );
        writeSelectedDisButton.setEnabled(
                connected
                        && client.isAuthenticated()
                        && selectedDisFirmware != null
                        && !otaInProgress
                        && !lightCommandInProgress
        );
        selectTftFirmwareButton.setEnabled(
                connected && client.isAuthenticated() && !otaInProgress && !lightCommandInProgress
        );
        writeSelectedTftButton.setEnabled(
                connected
                        && client.isAuthenticated()
                        && selectedTftFirmware != null
                        && !otaInProgress
                        && !lightCommandInProgress
        );
        if (!connected) {
            pairingInProgress = false;
            pairButton.setEnabled(false);
            pBreathColorButton.setEnabled(false);
            runningLightButton.setEnabled(false);
            pBreathFirmwareButton.setEnabled(false);
            disStockButton.setEnabled(false);
            disSpeedButton.setEnabled(false);
            disF2zRescueButton.setEnabled(false);
            disUnlockVoltageButton.setEnabled(false);
            disStockVoltageButton.setEnabled(false);
            tftStockButton.setEnabled(false);
            selectDisFirmwareButton.setEnabled(false);
            writeSelectedDisButton.setEnabled(false);
            selectTftFirmwareButton.setEnabled(false);
            writeSelectedTftButton.setEnabled(false);
            otaInProgress = false;
            lightCommandInProgress = false;
        }
    }

    private void status(String message) {
        if (operationStateView != null) {
            operationStateView.setText(message);
        }
    }

    private boolean hasPBreathFirmwareAsset() {
        if (PBreathFirmware.SHA256.length() != 64) {
            return false;
        }
        try (InputStream ignored = getAssets().open(PBreathFirmware.ASSET)) {
            return true;
        } catch (IOException ignored) {
            return false;
        }
    }

    private void showOtaProgress(String fileName, int fileSize) {
        if (progressGroup == null) {
            return;
        }
        progressGroup.setVisibility(View.VISIBLE);
        progressFileNameView.setText(
                fileName + " · " + String.format(Locale.US, "%,d", fileSize) + " B"
        );
        progressPercentView.setText("0%");
        progressBar.setProgress(0);
        otaProgressStartedAtMs = SystemClock.elapsedRealtime();
        otaProgressLastAtMs = 0;
        otaProgressLastPacket = 0;
        otaSmoothedMsPerPacket = 0;
        progressDetailView.setText("固件已校验，准备写入 · 剩余时间计算中");
        progressDetailView.setTextColor(Color.rgb(122, 132, 148));
    }

    private void updateOtaProgress(
            String channel,
            int percent,
            int packetIndex,
            int packetCount
    ) {
        if (progressGroup == null || progressGroup.getVisibility() != View.VISIBLE) {
            return;
        }
        int bounded = Math.max(0, Math.min(100, percent));
        progressBar.setProgress(bounded);
        progressPercentView.setText(bounded + "%");
        progressDetailView.setText(
                channel + " · " + packetIndex + " / " + packetCount
                        + " 块 · " + updateOtaRemainingTime(packetIndex, packetCount)
        );
    }

    private String updateOtaRemainingTime(int packetIndex, int packetCount) {
        long now = SystemClock.elapsedRealtime();
        if (packetCount <= 0 || packetIndex >= packetCount) {
            otaProgressLastAtMs = now;
            otaProgressLastPacket = packetIndex;
            return "预计剩余 00:00";
        }

        if (otaProgressLastAtMs > 0
                && packetIndex > otaProgressLastPacket) {
            int completedDelta = packetIndex - otaProgressLastPacket;
            long elapsedDelta = now - otaProgressLastAtMs;
            if (elapsedDelta > 0 && completedDelta > 0) {
                double sampleMsPerPacket =
                        elapsedDelta / (double) completedDelta;
                otaSmoothedMsPerPacket = otaSmoothedMsPerPacket <= 0
                        ? sampleMsPerPacket
                        : otaSmoothedMsPerPacket * 0.82
                                + sampleMsPerPacket * 0.18;
            }
        }

        otaProgressLastAtMs = now;
        otaProgressLastPacket = packetIndex;

        double msPerPacket = otaSmoothedMsPerPacket;
        if (msPerPacket <= 0 && packetIndex >= 3) {
            long totalElapsed = now - otaProgressStartedAtMs;
            if (totalElapsed > 0) {
                msPerPacket = totalElapsed / (double) packetIndex;
            }
        }
        if (msPerPacket <= 0) {
            return "预计剩余 计算中";
        }

        long remainingMs = Math.max(
                0L,
                Math.round(msPerPacket * (packetCount - packetIndex))
        );
        return "预计剩余 " + formatRemainingTime(remainingMs);
    }

    private String formatRemainingTime(long remainingMs) {
        long totalSeconds = Math.max(1L, (remainingMs + 999L) / 1000L);
        long hours = totalSeconds / 3600L;
        long minutes = totalSeconds % 3600L / 60L;
        long seconds = totalSeconds % 60L;
        if (hours > 0) {
            return String.format(
                    Locale.US,
                    "%d:%02d:%02d",
                    hours,
                    minutes,
                    seconds
            );
        }
        return String.format(Locale.US, "%02d:%02d", minutes, seconds);
    }

    private void finishOtaProgress(boolean success, String detail) {
        if (progressGroup == null || progressGroup.getVisibility() != View.VISIBLE) {
            return;
        }
        progressBar.setProgress(success ? 100 : progressBar.getProgress());
        progressPercentView.setText(
                success ? "100%" : progressBar.getProgress() + "%"
        );
        progressDetailView.setText(detail);
        progressDetailView.setTextColor(success
                ? Color.rgb(190, 198, 210)
                : Color.rgb(238, 75, 88));
    }

    private boolean hasPermissions() {
        for (String permission : requiredPermissions()) {
            if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        return true;
    }

    private static String[] requiredPermissions() {
        if (Build.VERSION.SDK_INT >= 31) {
            return new String[]{
                    Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.BLUETOOTH_CONNECT
            };
        }
        return new String[]{Manifest.permission.ACCESS_FINE_LOCATION};
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        if (requestCode != REQUEST_PICK_DIS_FIRMWARE
                && requestCode != REQUEST_PICK_TFT_FIRMWARE) {
            return;
        }
        Uri uri = data.getData();
        try {
            getContentResolver().takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
            );
        } catch (Exception ignored) {
        }
        loadFirmwareFile(uri, requestCode == REQUEST_PICK_TFT_FIRMWARE);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_PERMISSIONS) {
            boolean unfiltered = pendingUnfilteredScan;
            pendingUnfilteredScan = false;
            if (hasPermissions()) {
                startScan(unfiltered);
            } else {
                status("蓝牙扫描/连接权限未授予。");
            }
        }
    }

    @Override
    protected void onPause() {
        closePowerDiagnostic();
        closePowerPeak();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        closePowerDiagnostic();
        closePowerPeak();
        handler.removeCallbacksAndMessages(null);
        if (scanning && adapter != null) {
            try {
                adapter.getBluetoothLeScanner().stopScan(scanCallback);
            } catch (Exception ignored) {
            }
        }
        client.close();
        super.onDestroy();
    }

    private final ScanCallback scanCallback = new ScanCallback() {
        @Override
        public void onScanResult(int callbackType, ScanResult result) {
            BluetoothDevice device = result.getDevice();
            String name = result.getScanRecord() == null
                    ? null
                    : result.getScanRecord().getDeviceName();
            if (name == null || name.trim().isEmpty()) {
                try {
                    name = device.getName();
                } catch (SecurityException ignored) {
                }
            }
            List<UUID> services = new ArrayList<>();
            List<Integer> manufacturerIds = new ArrayList<>();
            if (result.getScanRecord() != null) {
                if (result.getScanRecord().getServiceUuids() != null) {
                    result.getScanRecord().getServiceUuids().forEach(
                            parcelUuid -> services.add(parcelUuid.getUuid())
                    );
                }
                android.util.SparseArray<byte[]> data =
                        result.getScanRecord().getManufacturerSpecificData();
                for (int index = 0; index < data.size(); index++) {
                    manufacturerIds.add(data.keyAt(index));
                }
            }
            scanHits.put(
                    device.getAddress(),
                    new ScanHit(
                            device,
                            name == null ? null : name.trim(),
                            result.getRssi(),
                            services,
                            manufacturerIds
                    )
            );
        }

        @Override
        public void onBatchScanResults(List<ScanResult> results) {
            for (ScanResult result : results) {
                onScanResult(ScanSettings.CALLBACK_TYPE_ALL_MATCHES, result);
            }
        }

        @Override
        public void onScanFailed(int errorCode) {
            runOnUiThread(() -> {
                if (!scanning) {
                    return;
                }
                handler.removeCallbacks(finishScanRunnable);
                scanning = false;
                activeScanUnfiltered = false;
                scanButton.setEnabled(true);
                unfilteredScanButton.setEnabled(true);
                status("BLE 扫描启动失败，错误码：" + errorCode);
            });
        }
    };

    private static String safeMessage(Throwable throwable) {
        Throwable value = throwable;
        while (value.getCause() != null) {
            value = value.getCause();
        }
        return value.getMessage() == null ? value.getClass().getSimpleName() : value.getMessage();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static final class ScanHit {
        final BluetoothDevice device;
        final String advertisedName;
        final int rssi;
        final List<UUID> services;
        final List<Integer> manufacturerIds;

        ScanHit(
                BluetoothDevice device,
                String advertisedName,
                int rssi,
                List<UUID> services,
                List<Integer> manufacturerIds
        ) {
            this.device = device;
            this.advertisedName = advertisedName;
            this.rssi = rssi;
            this.services = services;
            this.manufacturerIds = manufacturerIds;
        }

        String shortAddress() {
            String address = device.getAddress();
            if (address == null || address.length() < 5) {
                return "****";
            }
            return "****" + address.substring(address.length() - 5);
        }

        String inventoryLabel() {
            StringBuilder builder = new StringBuilder();
            String displayName = advertisedName == null ? "(unnamed)" : advertisedName;
            String modelLabel = VehicleModelCatalog.scanLabel(advertisedName);
            if (modelLabel != null) {
                builder.append(modelLabel).append('\n');
            }
            builder.append(displayName)
                    .append("  ")
                    .append(rssi)
                    .append(" dBm  [")
                    .append(shortAddress())
                    .append("]");
            if (displayName.startsWith("NBNavi")) {
                builder.append(" 仪表导航通道");
            }
            if (!manufacturerIds.isEmpty()) {
                builder.append(" mfg=");
                for (int index = 0; index < Math.min(2, manufacturerIds.size()); index++) {
                    if (index > 0) {
                        builder.append(',');
                    }
                    builder.append(String.format(
                            Locale.US,
                            "0x%04X",
                            manufacturerIds.get(index)
                    ));
                }
            }
            if (!services.isEmpty()) {
                builder.append(" svc=");
                for (int index = 0; index < Math.min(2, services.size()); index++) {
                    if (index > 0) {
                        builder.append(',');
                    }
                    String value = services.get(index).toString();
                    builder.append(value.length() > 18 ? value.substring(0, 18) : value);
                }
            }
            return builder.toString();
        }

        boolean isVehicleCandidate() {
            if (advertisedName == null) {
                return false;
            }
            if (advertisedName.startsWith("NBNavi")) {
                return false;
            }
            return VehicleModelCatalog.isKnownSerial(advertisedName)
                    || advertisedName.matches("^0W[A-Z0-9]{12}$");
        }
    }
}

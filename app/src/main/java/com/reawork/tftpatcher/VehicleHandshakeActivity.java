package com.reawork.tftpatcher;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanRecord;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;


import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.IntConsumer;

public final class VehicleHandshakeActivity extends Activity implements VehicleBleClient.Listener {
    private static final int REQUEST_PERMISSIONS = 2001;
    private static final int REQUEST_PICK_DIS_FIRMWARE = 2002;
    private static final int REQUEST_PICK_TFT_FIRMWARE = 2003;
    private static final int REQUEST_WIFI_PERMISSION = 2004;
    private static final int REQUEST_ENABLE_BLUETOOTH = 2005;
    private static final int REQUEST_F2Z_LIGHTING_FIRMWARE = 2006;
    private static final int REQUEST_TFT_WALLPAPER = 2007;
    private static final int REQUEST_TFT_WALLPAPER_ADJUST = 2008;
    private static final int PAGE_VEHICLE = 0;
    private static final int PAGE_TFT_SETTINGS = 1;
    private static final int PAGE_FIRMWARE = 2;
    private static final String[] PAGE_TITLES = {"我的车辆", "TFT 设置", "固件中心"};
    private static final String[] TFT_SCREEN_MODELS = {"D3X（五寸半彩）", "D2X（五寸全彩）"};
    private static final long SCAN_DURATION_MS = 8_000L;
    private static final String FIRMWARE_MZMIX_V1 = "MZMIX2024";
    private static final String FIRMWARE_MZMAX2025 = "MZMAX2025";
    private static final String FIRMWARE_MZ3_30 = "MZ3 30";
    private static final String FIRMWARE_FZ330 = "FZ330";
    private static final String FIRMWARE_FZ3_110 = "Fz3 110";
    private static final String FIRMWARE_MMAX2_110P = "Mmax2 110P";
    private static final String FIRMWARE_MMAX110_MK2 = "MMax110MK2";
    private static final String FIRMWARE_MZMIX25 = "MZ MIX 25";
    private static final String FIRMWARE_F2Z_110 = "F2z 110";
    private static final String FIRMWARE_F2Z_110MAX = "F2z 110 Max";
    private static final String FIRMWARE_CZ90 = "Cz90";
    private static final String FIRMWARE_NZMIX = "NZMIX";
    private static final String FIRMWARE_F90M = "F90M / Fz110 / 老款 FZMix";
    private static final String FIRMWARE_VZMIX = "VZ MIX";
    private static final String FIRMWARE_MZ1_30 = "MZ1 30";
    private static final String DIS_STOCK_ASSET =
            "DIS_WMDLB25FKA0960_v601_blueEncrypt.bin";
    private static final String DIS_STOCK_SHA256 =
            "7b1fe3e991e46bd17ae0f5bfd817efcaa00b94a4c895b58752c1e3742321e6f5";
    private static final String DIS_SPEED_ASSET =
            "DIS_WMDLB25FKA0960_v601_speed.bin";
    private static final String DIS_SPEED_SHA256 =
            "896707acff852ba2c8902ad6c9b424690130e72b3b2f5094ea0f0b3939b99973";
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
    private static final String MZ3_30_SPEED_TOGGLE_ASSET =
            "MZ3_30_speed_toggle.bin";
    private static final String MZ3_30_SPEED_TOGGLE_SHA256 =
            "2525ee29e400560ed312f5c793b0e392b3385cfd13959441069f72be44a22919";
    private static final int MZ3_30_SPEED_TOGGLE_ENCRYPTED_SIZE = 418160;
    private static final String MZ3_30_TFT_STOCK_ASSET =
            "MZ3_30_TFT_v607_stock.bin";
    private static final String MZ3_30_TFT_STOCK_SHA256 =
            "3b5a729d2f7977b278bd0588fa9f93934cd593255ccc00df68ff369f127c4034";
    private static final int MZ3_30_TFT_STOCK_ENCRYPTED_SIZE = 4019008;
    private static final String MZ3_30_TFT_EGG_ASSET =
            "MZ3_30_TFT_v607_egg.bin";
    private static final String MZ3_30_TFT_EGG_SHA256 =
            "7f2810f16761186f21523a213d3c5a3bdf3430c1408f0dd57ff5a4ada0223d93";
    private static final int MZ3_30_TFT_EGG_ENCRYPTED_SIZE = 3891272;
    private static final String FZ330_DIS_STOCK_ASSET =
            "FZ330_DIS_61358_stock.bin";
    private static final String FZ330_DIS_STOCK_SHA256 =
            "87b9c481a582a1d8f7ee98728470778fda569b98ef75d44415e075ffdbc2d86d";
    private static final String FZ330_DIS_SPEED_ASSET =
            "FZ330_DIS_61358_speed_v4.bin";
    private static final String FZ330_DIS_SPEED_SHA256 =
            "911364703f9833233b3b25f21ce02428cae53942d85f029fe1f1bcb85bf0f7f0";
    private static final int FZ330_DIS_ENCRYPTED_SIZE = 404728;
    private static final String FZ3_110_DIS_STOCK_ASSET =
            "FZ3_110_DIS_v14_1_11_stock.bin";
    private static final String FZ3_110_DIS_STOCK_SHA256 =
            "6517df9504977b51fd071415f57978ce337fef766abdae7f0cdf4d25277c25d4";
    private static final String FZ3_110_DIS_SPEED_ASSET =
            "FZ3_110_DIS_v14_1_11_speed.bin";
    private static final String FZ3_110_DIS_SPEED_SHA256 =
            "50e9ca9994b63bfc79838fe1b64b61970be5cf5f5dddf9264849f0616ccc720e";
    private static final int FZ3_110_DIS_ENCRYPTED_SIZE = 412776;
    private static final String MMAX2_110P_STOCK_ASSET =
            "MMAX2_110P_stock.bin";
    private static final String MMAX2_110P_STOCK_SHA256 =
            "412b037f2ddc043316cfb90625535be7cca685c630ff4b65d0d29f38c536d28c";
    private static final String MMAX2_110P_SPEED_ASSET =
            "MMAX2_110P_speed.bin";
    private static final String MMAX2_110P_SPEED_SHA256 =
            "0e463517e5e06d547525681e459807b21bc81496dd5c38d7d322e5e330a82641";
    private static final int MMAX2_110P_ENCRYPTED_SIZE = 431312;
    private static final String MMAX110_MK2_DIS_STOCK_ASSET = "MMAX110_MK2_stock.bin";
    private static final String MMAX110_MK2_DIS_STOCK_SHA256 =
            "ebfda3f868fcdd394e24c63cf28a8d69da78b1d9cd8ca5d5e1b7e5a50c9cbb86";
    private static final int MMAX110_MK2_DIS_ENCRYPTED_SIZE = 434656;
    private static final String MZMIX25_STOCK_ASSET =
            "MZMIX25_stock.bin";
    private static final String MZMIX25_STOCK_SHA256 =
            "10c06f9fb2fafeeefa9d6b5b5f2a23a571afa5b0392d961de9343c7299b835fe";
    private static final String MZMIX25_SPEED_ASSET =
            "MZMIX25_speed.bin";
    private static final String MZMIX25_SPEED_SHA256 =
            "c0023c8fbddc0ad9cc258203511becc8228633adf437f8a322c0b1369bc519bc";
    private static final int MZMIX25_ENCRYPTED_SIZE = 412736;
    private static final String MZMAX2025_DIS_CANDIDATE_ASSET = "MZMAX2025_DIS_candidate.bin";
    private static final String MZMAX2025_DIS_CANDIDATE_SHA256 =
            "1193810dc6e84fab9ebcdbff7bb91c771389c7f80ccad8a0d03e89953274480b";
    private static final int MZMAX2025_DIS_CANDIDATE_SIZE = 412736;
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
    private static final String NZMIX_DIS_V314_STOCK_ASSET = "NZMIX_DIS_v314_stock.bin";
    private static final String NZMIX_DIS_V314_STOCK_SHA256 =
            "3ac421aebd2fadc6026a8daa559b51108f7b76c91d9940c55c7da5866c98d380";
    private static final String NZMIX_DIS_V314_DISPLAY_ASSET = "NZMIX_DIS_v314_displayv4.bin";
    private static final String NZMIX_DIS_V314_DISPLAY_SHA256 =
            "d074a84e0ce663bb2f620964222ac7c4d69b177df6d53a136374b70f42503d67";
    private static final String NZMIX_DIS_BOOST_ASSET = "NZMIX_DIS_ThirdParty_PurpleStrobe.bin";
    private static final String NZMIX_DIS_BOOST_SHA256 =
            "6066979f355701cf663248c2269c828cb62013d2e1369154fe588c48b19c8747";
    private static final String NZMIX_DIS_BOOST_LABEL = "加速紫色爆闪解25";
    private static final int NZMIX_DIS_SIZE = 102408;
    private static final String F90M_DIS_STOCK_ASSET = "F90M_DIS_v2_5_11_stock.bin";
    private static final String F90M_DIS_STOCK_SHA256 =
            "f81b55eac73154d1d172dd04fd499adad5d2af99d95bb5639476117db5721e17";
    private static final String F90M_DIS_SPEED_ASSET = "F90M_DIS_v2_5_11_speed.bin";
    private static final String F90M_DIS_SPEED_SHA256 =
            "a55c25797249abb41282b1095c1d096d46562d8d8e8e663c3e4d99c56ea9a12c";
    private static final int F90M_DIS_SIZE = 103688;
    private static final String VZMIX_DIS_STOCK_ASSET = "VZMIX_DIS_v3_2_7_stock.bin";
    private static final String VZMIX_DIS_STOCK_SHA256 =
            "c6fec3c61b19a26b4b8e0c13e858a9d1d9ef21780ac816309944a8869b08734c";
    private static final String VZMIX_DIS_SPEED_ASSET = "VZMIX_DIS_v3_2_7_speed.bin";
    private static final String VZMIX_DIS_SPEED_SHA256 =
            "99d1da481d9b840d6dc93832f6f8b0e861500fe8c97161cdbf709e387fe23e62";
    private static final int VZMIX_DIS_SIZE = 99888;
    private static final String MZ1_30_DIS_STOCK_ASSET = "MZ1_30_DIS_v2_0_4_stock.bin";
    private static final String MZ1_30_DIS_STOCK_SHA256 =
            "01f9ae9a0d97ad2ec249cd91a7e3d6f72966a82d85221165a961a26fa35de80b";
    private static final String MZ1_30_DIS_SPEED_ASSET = "MZ1_30_DIS_v2_0_4_speed_kw.bin";
    private static final String MZ1_30_DIS_SPEED_SHA256 =
            "af40988b50df9ca53ca9f7d3587661e673ca4394d25ab6a44b678f5dbd1028d5";
    private static final int MZ1_30_DIS_SIZE = 367104;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private VehicleScan scanSession;

    private BluetoothAdapter adapter;
    private VehicleBleClient client;
    private final TftWifiOtaClient tftWifiOtaClient = new TftWifiOtaClient();
    private PairingKeyStore keyStore;
    private Button scanButton;
    private Button unfilteredScanButton;
    private Button pairButton;
    private Button pBreathColorButton;
    private Button runningLightButton;
    private Button displayCapButton;
    private AppDialog displayCapDialog;
    private Button tftWallpaperButton;
    private AppDialog tftWallpaperDialog;
    private boolean tftWallpaperInProgress;
    private long wallpaperPickerEpoch;
    private Boolean lastDisplayCap;
    private long displayCapEpoch;
    private boolean displayCapCommandInProgress;
    private boolean displayCapScreenActive;
    private Button powerDiagnosticButton;
    private PowerDiagnosticDialog powerDiagnosticDialog;
    private PowerPeakDialog powerPeakDialog;
    private long powerPeakOpenEpoch;
    private Button pBreathFirmwareButton;
    private Button f2zLightingFirmwareButton;
    private LinearLayout f2zLightingCard;
    private LinearLayout lightingSection;
    private LinearLayout mz3SpeedSection;
    private CheckBox mz3SpeedUnlockCheck;
    private TextView mz3SpeedStatusView;
    private boolean mz3SpeedCheckProgrammatic;
    private boolean mz3SpeedLastUnlocked;
    private LinearLayout firmwareSelector;
    private TextView firmwareDropdown;
    private TextView homeModelView;
    private FrameLayout pageHost;
    private final ScrollView[] pages = new ScrollView[PAGE_TITLES.length];
    private final LinearLayout[] pageNavItems = new LinearLayout[PAGE_TITLES.length];
    private TextView pageTitle;
    private int currentPage = PAGE_VEHICLE;
    private boolean pageAnimating;
    private Button disStockButton;
    private Button disSpeedButton;
    private Button disMz3ToggleButton;
    private Button disNzMixBoostButton;
    private Button tftMz3EggButton;
    private Button disF2zRescueButton;
    private TextView thirdPartyNoticeView;
    private Button tftStockButton;
    private Button tftMzMixMenuButton;
    private TextView tftMzMixMenuNotice;
    private long tftMzMixConnectionEpoch;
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
    private UiProgressView progressBar;
    private TextView reportView;
    private TextView customFirmwareInfo;
    private boolean pendingUnfilteredScan;
    private boolean pendingBluetoothScanUnfiltered;
    private boolean pairingInProgress;
    private boolean otaInProgress;
    /** DIS OTA transport. 128B is the validated default, 224B is experimental. */
    private boolean disFastTransport;
    private boolean wifiOtaInProgress;
    private TftOtaRequest pendingWifiOta;
    private boolean lightCommandInProgress;
    private long otaProgressStartedAtMs;
    private long otaProgressLastAtMs;
    private int otaProgressLastPacket;
    private double otaSmoothedMsPerPacket;
    private final LightingProtocol.State[] lastLighting = {
            LightingProtocol.defaultState(LightingProtocol.PARKING),
            LightingProtocol.defaultState(LightingProtocol.RUNNING)
    };
    private byte[] selectedDisFirmware;
    private boolean selectedDisFirmwareF2zLightingOnly;
    private byte[] selectedTftFirmware;
    private String selectedDisFirmwareName = "";
    private String selectedTftFirmwareName = "";
    private String selectedDisFirmwareSha256 = "";
    private String selectedTftFirmwareSha256 = "";
    private String selectedFirmware = FIRMWARE_MZMIX_V1;
    private int selectedTftScreen;
    private VehicleBleClient.Identity currentIdentity;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(AppUi.BG);
        getWindow().setNavigationBarColor(AppUi.BG);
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
        LinearLayout shell = AppUi.column(this);
        shell.setBackgroundColor(AppUi.BG);
        LinearLayout header = row();
        header.setPadding(dp(24), dp(14), dp(24), dp(16));
        LinearLayout heading = AppUi.column(this);
        TextView eyebrow = AppUi.text(this, getString(R.string.brand_name), 10, AppUi.MUTED);
        eyebrow.setLetterSpacing(.18f);
        heading.addView(eyebrow);
        pageTitle = AppUi.text(this, PAGE_TITLES[currentPage], 28, AppUi.TEXT);
        pageTitle.setTypeface(null, Typeface.BOLD);
        pageTitle.setPadding(0, dp(6), 0, 0);
        heading.addView(pageTitle);
        header.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        TextView version = AppUi.text(this, BuildConfig.VERSION_NAME, 12, AppUi.MUTED);
        version.setGravity(Gravity.CENTER);
        version.setPadding(dp(12), dp(8), dp(12), dp(8));
        version.setBackground(AppUi.shape(this, AppUi.SURFACE, AppUi.BORDER, 20));
        header.addView(version);
        shell.addView(header);

        pageHost = new FrameLayout(this);
        for (int index = 0; index < pages.length; index++) {
            ScrollView page = page();
            pages[index] = page;
            pageHost.addView(page, new FrameLayout.LayoutParams(-1, -1));
            page.setVisibility(index == currentPage ? View.VISIBLE : View.GONE);
        }
        buildVehiclePage((LinearLayout) pages[PAGE_VEHICLE].getChildAt(0));
        buildTftSettingsPage((LinearLayout) pages[PAGE_TFT_SETTINGS].getChildAt(0));
        buildFirmwarePage((LinearLayout) pages[PAGE_FIRMWARE].getChildAt(0));
        shell.addView(pageHost, new LinearLayout.LayoutParams(-1, 0, 1));
        shell.addView(buildStatusPanel());
        shell.addView(createBottomNavigation());
        updateFirmwareSelector();
        status("等待连接车辆");
        return shell;
    }

    private ScrollView page() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout body = AppUi.column(this);
        body.setPadding(dp(24), dp(4), dp(24), dp(24));
        scroll.addView(body);
        return scroll;
    }

    private void buildTftSettingsPage(LinearLayout root) {
        root.addView(createSectionLabel("屏幕型号"));
        TextView screenModel = AppUi.text(this, TFT_SCREEN_MODELS[selectedTftScreen], 16, AppUi.TEXT);
        root.addView(createDropdown("display", "选择屏幕型号", screenModel,
                () -> showDropdown("选择屏幕型号", TFT_SCREEN_MODELS, selectedTftScreen, which -> {
                    selectedTftScreen = which;
                    screenModel.setText(TFT_SCREEN_MODELS[which]);
                })));

        LinearLayout tools = AppUi.card(this);
        Button wallpaper = createOperationButton("TFT 蓝牙换图", R.drawable.ic_display_tile);
        wallpaper.setOnClickListener(view -> openTftTool(TftBleWallpaperActivity.class));
        addOperation(tools, wallpaper, 0);
        Button debugLogs = createOperationButton("TFT 调试日志", R.drawable.ic_display_tile);
        debugLogs.setOnClickListener(view -> openTftTool(TftDebugActivity.class));
        addOperation(tools, debugLogs, 0);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(16);
        root.addView(tools, params);
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    private void buildVehiclePage(LinearLayout root) {
        LinearLayout hero = AppUi.card(this);
        hero.setPadding(dp(22), dp(22), dp(22), dp(22));
        LinearLayout top = row();
        TextView label = AppUi.text(this, "车辆连接", 12, AppUi.MUTED);
        top.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
        connectionPillView = AppUi.text(this, "未连接", 11, AppUi.MUTED);
        connectionPillView.setPadding(dp(10), dp(5), dp(10), dp(5));
        top.addView(connectionPillView);
        hero.addView(top);
        LinearLayout identity = row();
        identity.setPadding(0, dp(24), 0, dp(22));
        ImageView vehicle = new ImageView(this);
        vehicle.setImageResource(R.drawable.app_icon_eye);
        vehicle.setScaleType(ImageView.ScaleType.FIT_CENTER);
        vehicle.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        identity.addView(vehicle, new LinearLayout.LayoutParams(dp(60), dp(60)));
        LinearLayout names = AppUi.column(this);
        names.setPadding(dp(16), 0, 0, 0);
        deviceNameView = AppUi.text(this, "连接你的九号", 21, AppUi.TEXT);
        deviceNameView.setTypeface(null, Typeface.BOLD);
        names.addView(deviceNameView);
        deviceMetaView = AppUi.text(this, "开启蓝牙，发现附近车辆", 12, AppUi.MUTED);
        deviceMetaView.setPadding(0, dp(7), 0, 0);
        names.addView(deviceMetaView);
        identity.addView(names, new LinearLayout.LayoutParams(0, -2, 1));
        hero.addView(identity);
        scanButton = createActionButton("扫描车辆", true);
        scanButton.setOnClickListener(v -> startScan());
        pairButton = createActionButton("配对认证", false);
        pairButton.setEnabled(false);
        pairButton.setOnClickListener(v -> confirmPairing());
        addTwoColumnActions(hero, scanButton, pairButton, 0);
        root.addView(hero, new LinearLayout.LayoutParams(-1, -2));

        unfilteredScanButton = createActionButton("全部设备", false);
        unfilteredScanButton.setOnClickListener(v -> startUnfilteredScan());
        disconnectButton = createActionButton("断开连接", false);
        disconnectButton.setEnabled(false);
        disconnectButton.setOnClickListener(v -> {
            if (otaInProgress || lightCommandInProgress) return;
            client.disconnect();
            updateConnectionUi(false);
        });
        LinearLayout utilityGroup = AppUi.card(this);
        utilityGroup.setPadding(dp(8), dp(6), dp(8), dp(6));
        addTwoColumnActions(utilityGroup, unfilteredScanButton, disconnectButton, 0);
        LinearLayout.LayoutParams utilityParams = new LinearLayout.LayoutParams(-1, -2);
        utilityParams.topMargin = dp(10);
        root.addView(utilityGroup, utilityParams);

        root.addView(createSectionLabel("车型方案"));
        LinearLayout model = AppUi.card(this);
        model.setPadding(dp(18), dp(16), dp(18), dp(16));
        LinearLayout modelRow = row();
        homeModelView = AppUi.text(this, selectedFirmware, 15, AppUi.TEXT);
        homeModelView.setTypeface(null, Typeface.BOLD);
        modelRow.addView(homeModelView, new LinearLayout.LayoutParams(0, -2, 1));
        modelRow.addView(new UiIconView(this, "chevron-down", AppUi.MUTED), new LinearLayout.LayoutParams(dp(20), dp(20)));
        model.addView(modelRow);
        model.setContentDescription("选择车型方案");
        AppMotion.pressFeedback(model);
        model.setOnClickListener(v -> showFirmwarePopup());
        root.addView(model);
        lightingSection = AppUi.column(this);
        lightingSection.setVisibility(FIRMWARE_MZMIX_V1.equals(selectedFirmware) ? View.VISIBLE : View.GONE);
        root.addView(lightingSection);
        lightingSection.addView(createSectionLabel("灯光"));
        LinearLayout lights = AppUi.card(this);
        lights.setPadding(dp(14), dp(14), dp(14), dp(14));
        pBreathColorButton = createOperationButton("P 档灯\n单色 · 闪烁 · 呼吸");
        pBreathColorButton.setOnClickListener(v -> showLightingPicker(LightingProtocol.PARKING));
        pBreathColorButton.setEnabled(false);
        runningLightButton = createOperationButton("行车灯\n颜色与动画独立设置");
        runningLightButton.setOnClickListener(v -> showLightingPicker(LightingProtocol.RUNNING));
        runningLightButton.setEnabled(false);
        powerDiagnosticButton = createOperationButton("功率诊断\n查看实时数据");
        powerDiagnosticButton.setOnClickListener(v -> showPowerDiagnostic());
        powerDiagnosticButton.setEnabled(false);
        addOperation(lights, pBreathColorButton, 0);
        addOperation(lights, runningLightButton, 0);
        addOperation(lights, powerDiagnosticButton, 0);
        lightingSection.addView(lights);
        displayCapButton = createOperationButton("修复仪表25显示漏洞\n点击读取");
        displayCapButton.setEnabled(false);
        displayCapButton.setOnClickListener(v -> showDisplayCap());
        lightingSection.addView(displayCapButton);
        tftWallpaperButton = createOperationButton("TFT 首页背景", R.drawable.ic_display_tile);
        tftWallpaperButton.setEnabled(false);
        tftWallpaperButton.setOnClickListener(v -> showTftWallpaper());
        lightingSection.addView(tftWallpaperButton);
        TextView hint = AppUi.text(this, "连接并认证后可调整灯光", 12, AppUi.MUTED);
        hint.setPadding(dp(2), dp(14), 0, 0);
        lightingSection.addView(hint);

        mz3SpeedSection = AppUi.column(this);
        mz3SpeedSection.setVisibility(View.GONE);
        mz3SpeedSection.addView(createSectionLabel("MZ3 30 速度显示"));
        LinearLayout mz3Card = AppUi.card(this);
        mz3Card.setPadding(dp(18), dp(16), dp(18), dp(16));
        mz3SpeedUnlockCheck = new CheckBox(this);
        mz3SpeedUnlockCheck.setText("解锁实际速度显示");
        mz3SpeedUnlockCheck.setTextColor(AppUi.TEXT);
        mz3SpeedUnlockCheck.setTextSize(15);
        mz3SpeedUnlockCheck.setTypeface(null, Typeface.BOLD);
        mz3SpeedUnlockCheck.setButtonTintList(new ColorStateList(
                new int[][]{
                        new int[]{android.R.attr.state_checked},
                        new int[]{}
                },
                new int[]{AppUi.ACCENT, AppUi.MUTED}
        ));
        mz3SpeedUnlockCheck.setEnabled(false);
        mz3SpeedUnlockCheck.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (mz3SpeedCheckProgrammatic) return;
            applyMz3SpeedUnlock(isChecked);
        });
        mz3Card.addView(mz3SpeedUnlockCheck, new LinearLayout.LayoutParams(-1, -2));
        mz3SpeedStatusView = AppUi.text(this, "连接 MZ3 30 后将自动读取当前速度显示状态（点击刷新）", 12, AppUi.MUTED);
        mz3SpeedStatusView.setPadding(dp(4), dp(8), 0, 0);
        mz3SpeedStatusView.setOnClickListener(v -> refreshMz3SpeedUnlockState());
        mz3Card.addView(mz3SpeedStatusView);
        TextView mz3WarnView = AppUi.text(
                this,
                "提示：必须使用 可控速度显示固件 选项才生效，使用其他固件可能会导致未知后果",
                12,
                AppUi.ACCENT
        );
        mz3WarnView.setPadding(dp(4), dp(8), 0, 0);
        mz3Card.addView(mz3WarnView);
        mz3SpeedSection.addView(mz3Card);
        root.addView(mz3SpeedSection);

        renderConnectionPill(false, false);
    }

    private void buildFirmwarePage(LinearLayout root) {
        TextView intro = AppUi.text(this, "选择车型，再选择需要的固件。", 13, AppUi.MUTED);
        intro.setPadding(0, 0, 0, dp(18));
        root.addView(intro);
        firmwareSelector = createFirmwareDropdown();
        root.addView(firmwareSelector);
        operationModelView = AppUi.text(this, "当前方案 · " + selectedFirmware, 12, AppUi.MUTED);
        operationModelView.setPadding(dp(2), dp(10), 0, dp(12));
        root.addView(operationModelView);
        pBreathFirmwareButton = createOperationButton(
                PBreathFirmware.LABEL + "\n菜单配套固件 · 灯效设置");
        pBreathFirmwareButton.setEnabled(false);
        pBreathFirmwareButton.setOnClickListener(v -> confirmPBreathFirmwareOta());
        LinearLayout featured = AppUi.card(this);
        featured.setPadding(dp(10), dp(8), dp(10), dp(8));
        addOperation(featured, pBreathFirmwareButton, 0);
        root.addView(featured);
        f2zLightingCard = AppUi.card(this);
        f2zLightingCard.setPadding(dp(10), dp(8), dp(10), dp(8));
        f2zLightingCard.setVisibility(View.GONE);
        f2zLightingFirmwareButton = createOperationButton(
                "F2Z 110 Max 灯效固件包\nDIS 2401 · 低 P 档灯与行车灯"
        );
        f2zLightingFirmwareButton.setOnClickListener(v -> openF2ZLightingFirmwareMaker());
        addOperation(f2zLightingCard, f2zLightingFirmwareButton, 0);
        root.addView(f2zLightingCard);
        LinearLayout stock = AppUi.card(this);
        stock.setPadding(dp(8), dp(6), dp(8), dp(6));
        disStockButton = createOperationButton("仪表控制器 DIS\n恢复原厂固件");
        disStockButton.setEnabled(false);
        disStockButton.setOnClickListener(v -> confirmDisStockOta());
        tftStockButton = createOperationButton("显示屏 TFT\n恢复原厂固件", R.drawable.ic_display_tile);
        tftStockButton.setEnabled(false);
        tftStockButton.setOnClickListener(v -> confirmTftOta());
        addOperation(stock, disStockButton, 0);
        addOperation(stock, tftStockButton, 0);
        addCollapsibleSection(root, "原厂恢复", stock);
        LinearLayout advanced = AppUi.card(this);
        advanced.setPadding(dp(8), dp(6), dp(8), dp(6));
        disSpeedButton = createOperationButton("仪表速度显示");
        disSpeedButton.setEnabled(false);
        disSpeedButton.setOnClickListener(v -> confirmDisSpeedOta());
        addOperation(advanced, disSpeedButton, 0);
        disNzMixBoostButton = createOperationButton(
                "DIS · NZMIX\n" + NZMIX_DIS_BOOST_LABEL + " · 第三方用户上传");
        disNzMixBoostButton.setVisibility(View.GONE);
        disNzMixBoostButton.setEnabled(false);
        disNzMixBoostButton.setOnClickListener(v -> confirmDisNzMixBoostOta());
        addOperation(advanced, disNzMixBoostButton, 0);
        disMz3ToggleButton = createOperationButton("DIS · MZ3 30\n可控速度显示固件（默认不解锁）");
        disMz3ToggleButton.setVisibility(View.GONE);
        disMz3ToggleButton.setEnabled(false);
        disMz3ToggleButton.setOnClickListener(v -> confirmDisMz3ToggleOta());
        addOperation(advanced, disMz3ToggleButton, 0);
        tftMz3EggButton = createOperationButton(
                "TFT · MZ3 30\n彩蛋功能固件 · v607（车机菜单开关）",
                R.drawable.ic_display_tile
        );
        tftMz3EggButton.setVisibility(View.GONE);
        tftMz3EggButton.setEnabled(false);
        tftMz3EggButton.setOnClickListener(v -> confirmTftMz3EggOta());
        addOperation(advanced, tftMz3EggButton, 0);
        tftMzMixMenuButton = createOperationButton(
                "MZMIX2024 菜单固件\n" + MzMixPowerPanelFirmware.LABEL, R.drawable.ic_display_tile);
        tftMzMixMenuButton.setVisibility(View.GONE);
        tftMzMixMenuButton.setEnabled(false);
        tftMzMixMenuButton.setOnClickListener(v -> confirmMzMixMenuTftOta());
        addOperation(advanced, tftMzMixMenuButton, 0);
        tftMzMixMenuNotice = AppUi.text(this,
                "需配套刷写 " + PBreathFirmware.LABEL + "，才能使用车辆设置与档位联动",
                12, AppUi.ACCENT);
        tftMzMixMenuNotice.setPadding(dp(16), 0, dp(16), dp(10));
        tftMzMixMenuNotice.setVisibility(View.GONE);
        advanced.addView(tftMzMixMenuNotice);
        disF2zRescueButton = createOperationButton("F2z 110 兼容恢复");
        disF2zRescueButton.setVisibility(View.GONE);
        disF2zRescueButton.setOnClickListener(v -> confirmF2zRescueOta());
        addOperation(advanced, disF2zRescueButton, 0);
        thirdPartyNoticeView = AppUi.text(this, "第三方提供", 11, AppUi.MUTED);
        thirdPartyNoticeView.setPadding(dp(16), 0, dp(16), dp(6));
        thirdPartyNoticeView.setVisibility(View.GONE);
        advanced.addView(thirdPartyNoticeView);
        addCollapsibleSection(root, "其他固件", advanced);
        LinearLayout custom = AppUi.card(this);
        custom.setPadding(dp(16), dp(16), dp(16), dp(16));
        customFirmwareInfo = AppUi.text(this, "选择 .bin 文件", 12, AppUi.MUTED);
        customFirmwareInfo.setPadding(0, 0, 0, dp(14));
        custom.addView(customFirmwareInfo);
        selectDisFirmwareButton = createActionButton("选择 DIS", false);
        selectDisFirmwareButton.setEnabled(true);
        selectDisFirmwareButton.setOnClickListener(v -> chooseFirmwareFile(false));
        writeSelectedDisButton = createActionButton("写入 DIS", true);
        writeSelectedDisButton.setEnabled(false);
        writeSelectedDisButton.setOnClickListener(v -> confirmSelectedFirmwareOta(false));
        addTwoColumnActions(custom, selectDisFirmwareButton, writeSelectedDisButton, 10);
        selectTftFirmwareButton = createActionButton("选择 TFT", false);
        selectTftFirmwareButton.setEnabled(true);
        selectTftFirmwareButton.setOnClickListener(v -> chooseFirmwareFile(true));
        writeSelectedTftButton = createActionButton("写入 TFT", true);
        writeSelectedTftButton.setEnabled(false);
        writeSelectedTftButton.setOnClickListener(v -> confirmSelectedFirmwareOta(true));
        addTwoColumnActions(custom, selectTftFirmwareButton, writeSelectedTftButton, 0);
        addCollapsibleSection(root, "本地文件", custom);
        reportView = AppUi.text(this, "READY", 11, AppUi.MUTED);
        reportView.setTextIsSelectable(true);
        reportView.setTypeface(Typeface.MONOSPACE);
        reportView.setPadding(dp(16), dp(16), dp(16), dp(16));
        reportView.setBackground(AppUi.shape(this, AppUi.SURFACE, AppUi.BORDER, 18));
        addCollapsibleSection(root, "运行记录", reportView);
    }

    private View buildStatusPanel() {
        LinearLayout panel = AppUi.column(this);
        panel.setPadding(dp(24), dp(10), dp(24), dp(12));
        panel.setBackgroundColor(AppUi.BG);
        panel.addView(AppUi.divider(this));
        View topSpace = AppUi.space(this, 8);
        panel.addView(topSpace);
        LinearLayout status = row();
        statusDotView = AppUi.text(this, "●", 8, AppUi.MUTED);
        statusDotView.setPadding(0, 0, dp(9), 0);
        status.addView(statusDotView);
        operationStateView = AppUi.text(this, "等待连接", 12, AppUi.MUTED);
        operationStateView.setMaxLines(3);
        status.addView(operationStateView, new LinearLayout.LayoutParams(0, -2, 1));
        panel.addView(status);
        progressGroup = AppUi.column(this);
        progressGroup.setVisibility(View.GONE);
        progressGroup.setPadding(0, dp(12), 0, 0);
        LinearLayout title = row();
        progressFileNameView = AppUi.text(this, "", 11, AppUi.MUTED);
        progressFileNameView.setMaxLines(1);
        progressFileNameView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.addView(progressFileNameView, new LinearLayout.LayoutParams(0, -2, 1));
        progressPercentView = AppUi.text(this, "0%", 13, AppUi.ACCENT);
        title.addView(progressPercentView);
        progressGroup.addView(title);
        progressBar = new UiProgressView(this);
        LinearLayout.LayoutParams bar = new LinearLayout.LayoutParams(-1, dp(5));
        bar.topMargin = dp(8);
        progressGroup.addView(progressBar, bar);
        progressDetailView = AppUi.text(this, "", 11, AppUi.MUTED);
        progressDetailView.setPadding(0, dp(7), 0, 0);
        progressGroup.addView(progressDetailView);
        panel.addView(progressGroup);
        return panel;
    }

    private void addCollapsibleSection(LinearLayout parent, String title, View content) {
        LinearLayout section = AppUi.column(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(14);
        parent.addView(section, lp);
        LinearLayout header = row();
        header.setPadding(dp(2), dp(12), dp(2), dp(12));
        TextView name = AppUi.text(this, title, 15, AppUi.TEXT);
        name.setTypeface(null, Typeface.BOLD);
        header.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        UiIconView chevron = new UiIconView(this, "chevron-down", AppUi.MUTED);
        header.addView(chevron, new LinearLayout.LayoutParams(dp(20), dp(20)));
        section.addView(header);
        content.setVisibility(View.GONE);
        section.addView(content, new LinearLayout.LayoutParams(-1, -2));
        header.setContentDescription(title + "，展开或收起");
        AppMotion.pressFeedback(header);
        header.setOnClickListener(v -> {
            boolean open = AppMotion.toggleExpansion(content);
            header.setSelected(open);
            header.setContentDescription(title + (open ? "，已展开" : "，已收起"));
            chevron.animate().rotation(open ? 180 : 0).setDuration(180).start();
        });
    }

    private Button createOperationButton(String text) { return createOperationButton(text, R.drawable.ic_board_tile); }
    private Button createOperationButton(String text, int iconResource) {
        Button button = createActionButton(text, false);
        button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        button.setTextSize(14);
        button.setLineSpacing(dp(4), 1f);
        button.setMaxLines(3);
        button.setPadding(dp(12), dp(8), dp(12), dp(8));
        button.setBackground(AppUi.shape(this, Color.TRANSPARENT, Color.TRANSPARENT, 14));
        button.setCompoundDrawablesWithIntrinsicBounds(iconResource, 0, R.drawable.ic_chevron_right, 0);
        button.setCompoundDrawablePadding(dp(14));
        return button;
    }

    private void addOperation(LinearLayout parent, Button button, int bottomMargin) {
        if (parent.getChildCount() > 0 && parent.getChildAt(parent.getChildCount()-1) instanceof Button) {
            View line = AppUi.divider(this);
            LinearLayout.LayoutParams divider = new LinearLayout.LayoutParams(-1, dp(1));
            divider.leftMargin = dp(12); divider.rightMargin = dp(12);
            parent.addView(line, divider);
        }
        button.setMinimumHeight(dp(76));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(bottomMargin);
        parent.addView(button, lp);
    }

    private void renderConnectionPill(boolean connected, boolean authenticated) {
        if (connectionPillView == null) return;
        connectionPillView.setText(authenticated ? "已认证" : connected ? "连接中" : "未连接");
        connectionPillView.setTextColor(authenticated ? AppUi.ACCENT : AppUi.MUTED);
        connectionPillView.setBackground(AppUi.shape(this, authenticated ? 0xFF402329 : AppUi.SURFACE_ALT, Color.TRANSPARENT, 18));
    }

    private LinearLayout createBottomNavigation() {
        LinearLayout shell = AppUi.column(this);
        shell.setBackgroundColor(AppUi.BG);
        shell.addView(AppUi.divider(this));
        LinearLayout nav = row();
        nav.setPadding(dp(16), dp(7), dp(16), dp(9));
        nav.setBackgroundColor(AppUi.BG);
        addPageNav(nav, PAGE_VEHICLE, "vehicle", "车辆");
        addPageNav(nav, PAGE_TFT_SETTINGS, "display", "TFT 设置");
        addPageNav(nav, PAGE_FIRMWARE, "firmware", "固件");
        LinearLayout settings = navItem("settings", "设置");
        nav.addView(settings, new LinearLayout.LayoutParams(0, dp(60), 1));
        settings.setOnClickListener(v -> openSettings());
        refreshNavigation();
        shell.addView(nav, new LinearLayout.LayoutParams(-1, -2));
        return shell;
    }

    private void addPageNav(LinearLayout nav, int page, String icon, String label) {
        LinearLayout item = navItem(icon, label);
        pageNavItems[page] = item;
        item.setOnClickListener(view -> switchPage(page));
        nav.addView(item, new LinearLayout.LayoutParams(0, dp(60), 1));
    }

    private LinearLayout navItem(String icon, String label) {
        LinearLayout item = AppUi.column(this);
        item.setGravity(Gravity.CENTER);
        item.addView(new UiIconView(this, icon, AppUi.MUTED), new LinearLayout.LayoutParams(dp(23), dp(23)));
        TextView name = AppUi.text(this, label, 10, AppUi.MUTED);
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, dp(4), 0, 0);
        item.addView(name, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        ));
        item.setContentDescription(label);
        AppMotion.pressFeedback(item);
        return item;
    }

    private void refreshNavigation() {
        for (int i = 0; i < pageNavItems.length; i++) {
            LinearLayout item = pageNavItems[i];
            boolean selected = i == currentPage;
            item.setSelected(selected);
            item.setBackground(AppUi.shape(this,
                    selected ? 0x26EE4B58 : Color.TRANSPARENT,
                    selected ? 0x40EE4B58 : Color.TRANSPARENT, 18));
            ((TextView) item.getChildAt(1)).setTextColor(selected ? AppUi.ACCENT : AppUi.MUTED);
            ((UiIconView) item.getChildAt(0)).setColor(selected ? AppUi.ACCENT : AppUi.MUTED);
        }
    }

    private void switchPage(int page) {
        if (page == currentPage || pageAnimating) return;
        pageAnimating = true;
        View outgoing = pages[currentPage];
        View incoming = pages[page];
        int direction = page > currentPage ? 1 : -1;
        int width = pageHost.getWidth();
        incoming.setTranslationX(direction * width);
        incoming.setVisibility(View.VISIBLE);
        outgoing.animate().translationX(-direction * width).setDuration(260).withEndAction(() -> {
            outgoing.setVisibility(View.GONE); outgoing.setTranslationX(0); pageAnimating = false;
        }).start();
        incoming.animate().translationX(0).setDuration(260).start();
        currentPage = page;
        pageTitle.setText(PAGE_TITLES[page]);
        refreshNavigation();
    }

    private void openSettings() {
        if (isFinishing() || isDestroyed()) return;
        startActivity(new Intent(this, SettingsActivity.class));
        overridePendingTransition(R.anim.settings_page_enter, R.anim.settings_page_exit);
    }

    private void openTftTool(Class<? extends Activity> activity) {
        startActivity(new Intent(this, activity));
        overridePendingTransition(R.anim.settings_page_enter, R.anim.settings_page_exit);
    }

    @Override
    public void onBackPressed() {
        if (pageAnimating) return;
        if (currentPage != PAGE_VEHICLE) {
            switchPage(PAGE_VEHICLE);
            return;
        }
        if (otaInProgress) {
            new AppDialog.Builder(this).setTitle("正在写入固件")
                    .setMessage("完成后再退出页面。")
                    .setPositiveButton("继续等待", null).show();
            return;
        }
        super.onBackPressed();
    }

    private void showStartupDisclaimer() {
        if (isFinishing() || isDestroyed()) return;
        new AppDialog.Builder(this)
                .setTitle("免责声明")
                .setMessage("本工具用于个人设备调试与维护。写入前请确认车型、仪表和固件匹配。"
                        + "误刷可能导致仪表或车辆不可用、失去保修，后果由使用者承担。"
                        + "第三方固件请自行核验来源与完整性。"
                        + "\n\n本工具免费。倒卖和任何收费与开发者无关，请勿付费获取。")
                .setPositiveButton("我已知晓并继续", null)
                .setNegativeButton("退出", (dialog, which) -> finishAndRemoveTask())
                .setCancelable(false)
                .show();
    }

    private TextView createSectionLabel(String title) {
        TextView label = AppUi.text(this, title, 14, AppUi.TEXT);
        label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        android.graphics.drawable.GradientDrawable marker = AppUi.shape(this, AppUi.ACCENT, 0, 2);
        marker.setBounds(0, 0, dp(3), dp(14));
        label.setCompoundDrawables(marker, null, null, null);
        label.setCompoundDrawablePadding(dp(10));
        label.setPadding(dp(2), dp(24), 0, dp(12));
        return label;
    }

    private Button createActionButton(String label, boolean primary) {
        Button button = new Button(this);
        button.setText(label);
        AppUi.styleButton(button, primary);
        return button;
    }

    private void addTwoColumnActions(LinearLayout parent, Button left, Button right, int margin) {
        LinearLayout row = row();
        left.setMinimumHeight(dp(50));
        right.setMinimumHeight(dp(50));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(margin); parent.addView(row, lp);
        LinearLayout.LayoutParams a = new LinearLayout.LayoutParams(0, -1, 1); a.rightMargin = dp(5);
        LinearLayout.LayoutParams b = new LinearLayout.LayoutParams(0, -1, 1); b.leftMargin = dp(5);
        row.addView(left, a); row.addView(right, b);
    }

    private LinearLayout createFirmwareDropdown() {
        firmwareDropdown = AppUi.text(this, selectedFirmware, 16, AppUi.TEXT);
        return createDropdown("firmware", "选择车型方案", firmwareDropdown, this::showFirmwarePopup);
    }

    private LinearLayout createDropdown(String iconName, String title, TextView value, Runnable open) {
        LinearLayout holder = AppUi.card(this);
        holder.setPadding(dp(18), dp(18), dp(18), dp(18));
        LinearLayout row = row();
        UiIconView icon = new UiIconView(this, iconName, AppUi.ACCENT);
        row.addView(icon, new LinearLayout.LayoutParams(dp(26), dp(26)));
        value.setTypeface(null, Typeface.BOLD);
        value.setPadding(dp(14), 0, 0, 0);
        row.addView(value, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(new UiIconView(this, "chevron-down", AppUi.MUTED), new LinearLayout.LayoutParams(dp(20), dp(20)));
        holder.addView(row);
        holder.setContentDescription(title);
        AppMotion.pressFeedback(holder);
        holder.setOnClickListener(view -> open.run());
        return holder;
    }

    private void showFirmwarePopup() {
        if (otaInProgress || lightCommandInProgress) return;
        String[] models = {FIRMWARE_MZMIX_V1, FIRMWARE_MZMAX2025,
                FIRMWARE_MZ3_30, FIRMWARE_FZ330, FIRMWARE_FZ3_110, FIRMWARE_MMAX2_110P,
                FIRMWARE_MMAX110_MK2, FIRMWARE_MZMIX25, FIRMWARE_F2Z_110, FIRMWARE_F2Z_110MAX,
                FIRMWARE_CZ90, FIRMWARE_NZMIX, FIRMWARE_F90M, FIRMWARE_VZMIX, FIRMWARE_MZ1_30};
        int selected = java.util.Arrays.asList(models).indexOf(selectedFirmware);
        showDropdown("选择车型方案", models, selected, which -> {
            selectedFirmware = models[which];
            updateFirmwareSelector();
        });
    }

    private void showDropdown(String title, String[] options, int selected, IntConsumer onSelection) {
        new AppDialog.Builder(this).setTitle(title)
                .setSingleChoiceItems(options, selected, (dialog, which) -> {
                    onSelection.accept(which);
                    dialog.dismiss();
                }).setNegativeButton("取消", null).show();
    }

    private void updateFirmwareSelector() {
        if (lightingSection != null) {
            lightingSection.setVisibility(FIRMWARE_MZMIX_V1.equals(selectedFirmware)
                    ? View.VISIBLE : View.GONE);
        }
        if (homeModelView != null) homeModelView.setText(selectedFirmware);
        if (pBreathFirmwareButton != null) {
            View group = (View) pBreathFirmwareButton.getParent();
            group.setVisibility(FIRMWARE_MZMIX_V1.equals(selectedFirmware) ? View.VISIBLE : View.GONE);
        }
        if (f2zLightingCard != null) {
            f2zLightingCard.setVisibility(isF2z110MaxProfile() ? View.VISIBLE : View.GONE);
        }
        if (f2zLightingFirmwareButton != null) {
            f2zLightingFirmwareButton.setEnabled(!otaInProgress && !lightCommandInProgress);
        }
        boolean hasSpeedDis = hasDisSpeedFirmwareForSelection();
        String operationProfile = operationProfileLabel();
        if (firmwareSelector != null) {
            firmwareSelector.setEnabled(!otaInProgress);
        }
        if (firmwareDropdown != null) {
            firmwareDropdown.setText(selectedFirmware);
            firmwareDropdown.setEnabled(!otaInProgress);
        }
        if (operationModelView != null) {
            operationModelView.setText(
                    "当前方案 · " + selectedFirmware
            );
        }
        if (disSpeedButton != null) {
            disSpeedButton.setVisibility(View.VISIBLE);
            disSpeedButton.setText(!hasSpeedDis
                    ? "DIS · " + operationProfile + "\n暂无单独的解速固件"
                    : isMzMax2025Profile()
                    ? "DIS · MZMAX2025\n候选显示分支 · 未测试"
                    : isNzMixProfile()
                    ? "DIS · NZMIX\n第三方显示固件 · V1.3.14"
                    : isF90mProfile()
                    ? "DIS · F90M / Fz110 / 老款 FZMix\n解速固件 · v2.5.11"
                    : isVzMixProfile()
                    ? "DIS · VZ MIX v3.2.7\n解速固件\n第三方用户上传"
                    : isMz1Profile()
                    ? "DIS · MZ1 30 v2.0.4\n解速 + KW 固件\n第三方用户上传"
                    : "DIS · " + operationProfile + "\n仅写入速度解锁");
            disSpeedButton.setEnabled(
                    client.isAuthenticated()
                            && hasSpeedDis
                            && !otaInProgress
                            && !lightCommandInProgress
            );
        }
        if (disNzMixBoostButton != null) {
            disNzMixBoostButton.setVisibility(isNzMixProfile() ? View.VISIBLE : View.GONE);
            disNzMixBoostButton.setEnabled(canWriteNzMixBoost(client.isAuthenticated()));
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
        if (disMz3ToggleButton != null) {
            disMz3ToggleButton.setVisibility(
                    isMz3Profile() ? View.VISIBLE : View.GONE
            );
            disMz3ToggleButton.setEnabled(
                    isMz3Profile()
                            && client.isAuthenticated()
                            && !otaInProgress
                            && !lightCommandInProgress
            );
        }
        if (tftMz3EggButton != null) {
            tftMz3EggButton.setVisibility(
                    isMz3Profile() ? View.VISIBLE : View.GONE
            );
            tftMz3EggButton.setEnabled(
                    isMz3Profile()
                            && client.isAuthenticated()
                            && !otaInProgress
                            && !lightCommandInProgress
            );
        }
        if (disStockButton != null) {
            disStockButton.setText(isNzMixProfile()
                    ? "DIS · NZMIX\n恢复原厂固件 · V1.3.14"
                    : isF90mProfile()
                    ? "DIS · F90M / Fz110 / 老款 FZMix\n恢复原厂固件 · V2.5.11"
                    : isVzMixProfile()
                    ? "DIS · VZ MIX v3.2.7\n恢复原厂固件\n第三方用户上传"
                    : isMz1Profile()
                    ? "DIS · MZ1 30 v2.0.4\n恢复原厂固件\n第三方用户上传"
                    : "DIS · " + operationProfile + "\n恢复原厂固件");
            disStockButton.setEnabled(
                    client.isAuthenticated()
                            && !otaInProgress
                            && !lightCommandInProgress
            );
        }
        if (thirdPartyNoticeView != null) {
            thirdPartyNoticeView.setText(isMzMax2025Profile()
                    ? "拾贰提供候选固件 · 未经实车验证"
                    : "第三方提供");
            thirdPartyNoticeView.setVisibility(
                    isThirdPartySpeedProfile() && !isNzMixProfile()
                            ? View.VISIBLE
                            : View.GONE
            );
        }
        boolean hasTft = hasTftFirmwareForSelection();
        if (tftStockButton != null) {
            tftStockButton.setText(hasTft
                    ? isF2z110Profile()
                    ? "TFT · 彩屏仪表\n写入临时固件 · v342"
                    : isFz330Profile()
                    ? "TFT · FZ330\n恢复原厂固件 · v2.5.15"
                    : isFz3110Profile()
                    ? "TFT · Fz3 110\n恢复原厂固件 · v607"
                    : isMzMax2025Profile()
                    ? "TFT · MZMAX2025\nv607 共用载荷 · 静态匹配"
                    : isMz3Profile()
                    ? "TFT · 彩屏仪表\n恢复原厂固件 · v607"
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
        updateMzMixMenuTftButtons(client.isAuthenticated());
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
        if (displayCapButton != null) displayCapButton.setEnabled(pBreathReady);
        if (tftWallpaperButton != null) {
            tftWallpaperButton.setEnabled(pBreathReady && !client.isOtaInProgress());
        }
        if (pBreathFirmwareButton != null) {
            pBreathFirmwareButton.setEnabled(pBreathReady && hasPBreathFirmwareAsset());
        }
        if (f2zLightingFirmwareButton != null) {
            f2zLightingFirmwareButton.setEnabled(!otaInProgress && !lightCommandInProgress);
        }
        status("已选择 " + selectedFirmware + " 固件");
    }

    private String operationProfileLabel() {
        if (isVzMixProfile()) {
            return "VZ MIX DIS v3.2.7";
        }
        if (isMz1Profile()) {
            return "MZ1 30 DIS v2.0.4";
        }
        if (isF90mProfile()) {
            return "F90M / Fz110 / 老款 FZMix DIS v2.5.11";
        }
        if (isNzMixProfile()) {
            return "NZMIX DIS V1.3.14";
        }
        if (isMzMax2025Profile()) {
            return "MZMAX2025 DIS v3.1.5";
        }
        if (isFz330Profile()) {
            return "FZ330 DIS 61358";
        }
        if (isFz3110Profile()) {
            return "Fz3 110 DIS v14.1.11";
        }
        if (isMmax2Profile()) {
            return "Mmax2 110P v6.4.1";
        }
        if (isMmax110Mk2Profile()) {
            return FIRMWARE_MMAX110_MK2;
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
        if (isVzMixProfile()) {
            return VZMIX_DIS_STOCK_ASSET;
        }
        if (isMz1Profile()) {
            return MZ1_30_DIS_STOCK_ASSET;
        }
        if (isF90mProfile()) {
            return F90M_DIS_STOCK_ASSET;
        }
        if (isNzMixProfile()) {
            return NZMIX_DIS_V314_STOCK_ASSET;
        }
        if (isMzMax2025Profile()) {
            return MZMIX25_STOCK_ASSET;
        }
        if (isFz330Profile()) {
            return FZ330_DIS_STOCK_ASSET;
        }
        if (isFz3110Profile()) {
            return FZ3_110_DIS_STOCK_ASSET;
        }
        if (isMz3Profile()) {
            return MZ3_30_ORIGINAL_ASSET;
        }
        if (isMmax2Profile()) {
            return MMAX2_110P_STOCK_ASSET;
        }
        if (isMmax110Mk2Profile()) {
            return MMAX110_MK2_DIS_STOCK_ASSET;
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
        if (isVzMixProfile()) {
            return VZMIX_DIS_STOCK_SHA256;
        }
        if (isMz1Profile()) {
            return MZ1_30_DIS_STOCK_SHA256;
        }
        if (isF90mProfile()) {
            return F90M_DIS_STOCK_SHA256;
        }
        if (isNzMixProfile()) {
            return NZMIX_DIS_V314_STOCK_SHA256;
        }
        if (isMzMax2025Profile()) {
            return MZMIX25_STOCK_SHA256;
        }
        if (isFz330Profile()) {
            return FZ330_DIS_STOCK_SHA256;
        }
        if (isFz3110Profile()) {
            return FZ3_110_DIS_STOCK_SHA256;
        }
        if (isMz3Profile()) {
            return MZ3_30_ORIGINAL_SHA256;
        }
        if (isMmax2Profile()) {
            return MMAX2_110P_STOCK_SHA256;
        }
        if (isMmax110Mk2Profile()) {
            return MMAX110_MK2_DIS_STOCK_SHA256;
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
        if (isVzMixProfile()) {
            return VZMIX_DIS_SPEED_ASSET;
        }
        if (isMz1Profile()) {
            return MZ1_30_DIS_SPEED_ASSET;
        }
        if (isF90mProfile()) {
            return F90M_DIS_SPEED_ASSET;
        }
        if (isNzMixProfile()) {
            return NZMIX_DIS_V314_DISPLAY_ASSET;
        }
        if (isMzMax2025Profile()) {
            return MZMAX2025_DIS_CANDIDATE_ASSET;
        }
        if (isFz330Profile()) {
            return FZ330_DIS_SPEED_ASSET;
        }
        if (isFz3110Profile()) {
            return FZ3_110_DIS_SPEED_ASSET;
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
        if (isVzMixProfile()) {
            return VZMIX_DIS_SPEED_SHA256;
        }
        if (isMz1Profile()) {
            return MZ1_30_DIS_SPEED_SHA256;
        }
        if (isF90mProfile()) {
            return F90M_DIS_SPEED_SHA256;
        }
        if (isNzMixProfile()) {
            return NZMIX_DIS_V314_DISPLAY_SHA256;
        }
        if (isMzMax2025Profile()) {
            return MZMAX2025_DIS_CANDIDATE_SHA256;
        }
        if (isFz330Profile()) {
            return FZ330_DIS_SPEED_SHA256;
        }
        if (isFz3110Profile()) {
            return FZ3_110_DIS_SPEED_SHA256;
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
        if (isVzMixProfile()) {
            return VZMIX_DIS_SIZE;
        }
        if (isMz1Profile()) {
            return MZ1_30_DIS_SIZE;
        }
        if (isF90mProfile()) {
            return F90M_DIS_SIZE;
        }
        if (isNzMixProfile()) {
            return NZMIX_DIS_SIZE;
        }
        if (isMzMax2025Profile()) {
            return MZMAX2025_DIS_CANDIDATE_SIZE;
        }
        if (isFz330Profile()) {
            return FZ330_DIS_ENCRYPTED_SIZE;
        }
        if (isFz3110Profile()) {
            return FZ3_110_DIS_ENCRYPTED_SIZE;
        }
        if (isMz3Profile()) {
            return MZ3_30_ENCRYPTED_SIZE;
        }
        if (isMmax2Profile()) {
            return MMAX2_110P_ENCRYPTED_SIZE;
        }
        if (isMmax110Mk2Profile()) {
            return MMAX110_MK2_DIS_ENCRYPTED_SIZE;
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

    private boolean isMzMixProfile() {
        return FIRMWARE_MZMIX_V1.equals(selectedFirmware);
    }

    private boolean isMzMax2025Profile() {
        return FIRMWARE_MZMAX2025.equals(selectedFirmware);
    }

    private boolean isMz3Profile() {
        return FIRMWARE_MZ3_30.equals(selectedFirmware);
    }

    private boolean isFz330Profile() {
        return FIRMWARE_FZ330.equals(selectedFirmware);
    }

    private boolean isFz3110Profile() {
        return FIRMWARE_FZ3_110.equals(selectedFirmware);
    }

    private boolean isMmax2Profile() {
        return FIRMWARE_MMAX2_110P.equals(selectedFirmware);
    }

    private boolean isMmax110Mk2Profile() {
        return FIRMWARE_MMAX110_MK2.equals(selectedFirmware);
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

    private boolean isNzMixProfile() {
        return FIRMWARE_NZMIX.equals(selectedFirmware);
    }

    private boolean isF90mProfile() {
        return FIRMWARE_F90M.equals(selectedFirmware);
    }

    private boolean isVzMixProfile() {
        return FIRMWARE_VZMIX.equals(selectedFirmware);
    }

    private boolean isMz1Profile() {
        return FIRMWARE_MZ1_30.equals(selectedFirmware);
    }

    private boolean isF2zProfile() {
        return isF2z110Profile() || isF2z110MaxProfile();
    }

    private boolean isThirdPartySpeedProfile() {
        return isMmax2Profile() || isMzMix25Profile() || isCz90Profile()
                || isMzMax2025Profile() || isNzMixProfile() || isF90mProfile();
    }

    private boolean hasTftFirmwareForSelection() {
        return isMzMixProfile() || isF2z110Profile() || isMz3Profile()
                || isMzMax2025Profile() || isFz330Profile() || isFz3110Profile();
    }

    private boolean hasDisSpeedFirmwareForSelection() {
        return !isMmax110Mk2Profile();
    }

    private boolean canWriteNzMixBoost(boolean authenticated) {
        return authenticated && isNzMixProfile() && !otaInProgress && !lightCommandInProgress;
    }

    private String tftAssetForSelection() {
        if (isMzMax2025Profile() || isFz330Profile() || isFz3110Profile()) {
            return MZ3_30_TFT_STOCK_ASSET;
        }
        if (isF2z110Profile()) {
            return F2Z_110_TFT_ASSET;
        }
        if (isMz3Profile()) {
            return MZ3_30_TFT_STOCK_ASSET;
        }
        if (isMzMixProfile()) {
            return TFT_STOCK_ASSET;
        }
        throw new IllegalStateException("当前固件型号暂无 TFT 固件：" + selectedFirmware);
    }

    private String tftSha256ForSelection() {
        if (isMzMax2025Profile() || isFz330Profile() || isFz3110Profile()) {
            return MZ3_30_TFT_STOCK_SHA256;
        }
        if (isF2z110Profile()) {
            return F2Z_110_TFT_SHA256;
        }
        if (isMz3Profile()) {
            return MZ3_30_TFT_STOCK_SHA256;
        }
        if (isMzMixProfile()) {
            return TFT_STOCK_SHA256;
        }
        throw new IllegalStateException("当前固件型号暂无 TFT 固件：" + selectedFirmware);
    }

    private int tftEncryptedSizeForSelection() {
        if (isMzMax2025Profile() || isFz330Profile() || isFz3110Profile()) {
            return MZ3_30_TFT_STOCK_ENCRYPTED_SIZE;
        }
        if (isF2z110Profile()) {
            return F2Z_110_TFT_ENCRYPTED_SIZE;
        }
        if (isMz3Profile()) {
            return MZ3_30_TFT_STOCK_ENCRYPTED_SIZE;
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
            showBluetoothEnablePrompt(unfiltered);
            return;
        }
        if (scanSession != null) return;
        try {
            BluetoothLeScanner scanner = adapter.getBluetoothLeScanner();
            if (scanner == null) {
                status("BLE 扫描器暂不可用，请确认蓝牙已开启。");
                return;
            }
            scanSession = new VehicleScan(scanner, unfiltered);
            scanSession.start();
        } catch (SecurityException error) {
            status("BLE 扫描权限被系统拒绝，请检查蓝牙扫描权限。");
        }
    }

    private void showBluetoothEnablePrompt(boolean unfiltered) {
        status("请开启蓝牙后搜索附近车辆。");
        new AppDialog.Builder(this)
                .setTitle("蓝牙未开启")
                .setMessage("开启蓝牙后才能扫描和连接车辆。现在开启蓝牙吗？")
                .setPositiveButton("开启蓝牙", (dialog, which) -> {
                    pendingBluetoothScanUnfiltered = unfiltered;
                    try {
                        startActivityForResult(
                                new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE),
                                REQUEST_ENABLE_BLUETOOTH
                        );
                    } catch (SecurityException | android.content.ActivityNotFoundException error) {
                        pendingBluetoothScanUnfiltered = false;
                        status("无法打开系统蓝牙设置，请手动开启蓝牙后重试。");
                    }
                })
                .setNegativeButton("取消", (dialog, which) ->
                        status("蓝牙未开启，无法搜索车辆。"))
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
                    (hit.advertisedName == null ? selectedAddress
                            : VehicleModelCatalog.visibleDeviceName(hit.advertisedName))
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
        if (serial != null) serial = serial.trim();
        if (serial == null || serial.length() < 4) {
            return;
        }
        String code = serial.substring(0, 4).toUpperCase(Locale.US);
        String targetProfile = null;
        if ("0WDA".equals(code)) {
            targetProfile = FIRMWARE_MZMIX_V1;
        } else if ("4LDA".equals(code) || "4LDB".equals(code)) {
            targetProfile = FIRMWARE_MZ3_30;
        } else if ("36DC".equals(code)) {
            targetProfile = FIRMWARE_FZ330;
        } else if ("36DB".equals(code)) {
            targetProfile = FIRMWARE_FZ3_110;
        } else if ("2PDE".equals(code) || "2PDD".equals(code)) {
            // Mz110 (2PDD) is vehicle-tested to flash the MZ MIX 25 stock and
            // speed-unlock firmware, so it shares the same profile.
            targetProfile = FIRMWARE_MZMIX25;
        } else if ("1RDA".equals(code) || "1RDF".equals(code)) {
            targetProfile = FIRMWARE_MMAX2_110P;
        } else if ("2VDA".equals(code)) {
            targetProfile = FIRMWARE_MMAX110_MK2;
        // 2PDA maps to both MZMAX2025 and MMAX2 110P in the local catalog;
        // leave the firmware profile unchanged so the user can choose explicitly.
        } else if ("0KDK".equals(code)) {
            targetProfile = FIRMWARE_F2Z_110MAX;
        } else if ("0MDA".equals(code)) {
            targetProfile = FIRMWARE_CZ90;
        } else if ("N9DP".equals(code) || VehicleModelCatalog.isF90mSerial(serial)) {
            // Fz110 and F90M share DIS v2.5.11 and its locked 128 B OTA profile.
            targetProfile = FIRMWARE_F90M;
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
        new AppDialog.Builder(this)
                .setTitle("确认临时配对")
                .setMessage(
                        "配对会更新连接密钥。请在 60 秒内按下车辆按键确认。"
                )
                .setPositiveButton("开始配对", (dialog, which) -> executePairing())
                .setNegativeButton("取消", null)
                .show();
    }

    private void executePairing() {
        pairingInProgress = true;
        pairButton.setEnabled(false);
        status("正在配对，请按车辆按键确认…");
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

    private void openF2ZLightingFirmwareMaker() {
        if (!isF2z110MaxProfile()) {
            status("F2Z 灯效包仅适用于 F2z 110 Max / DIS 2401。");
            return;
        }
        if (currentIdentity != null && currentIdentity.serial != null
                && !currentIdentity.serial.trim().toUpperCase(Locale.US).startsWith("0KDK")) {
            status("当前连接车辆不是 0KDK F2z 110 Max，已停止打开灯效制作页。");
            return;
        }
        if (otaInProgress || lightCommandInProgress) {
            status("已有固件操作正在执行。");
            return;
        }
        Intent intent = new Intent(this, F2ZLightingFirmwareActivity.class);
        intent.putExtra(F2ZLightingFirmwareActivity.EXTRA_MODEL_LABEL, f2zModelLabel());
        startActivityForResult(intent, REQUEST_F2Z_LIGHTING_FIRMWARE);
        overridePendingTransition(R.anim.settings_page_enter, R.anim.settings_page_exit);
    }

    private String f2zModelLabel() {
        if (currentIdentity != null && currentIdentity.serial != null
                && currentIdentity.serial.trim().toUpperCase(Locale.US).startsWith("0KDK")) {
            return "自动识别：F2z 110 Max（0KDK）";
        }
        return "当前方案：F2z 110 Max / DIS 2401";
    }

    private void applyGeneratedF2ZFirmware(F2ZFirmwareHandoff.Entry entry) {
        if (entry == null) return;
        if (!isF2z110MaxProfile()) {
            status("生成的 DIS 2401 灯效包仅适用于 F2z 110 Max，未填入本地固件。");
            return;
        }
        selectedDisFirmware = entry.bytes;
        selectedDisFirmwareF2zLightingOnly = true;
        selectedDisFirmwareName = entry.name;
        selectedDisFirmwareSha256 = entry.sha256;
        updateCustomFirmwareInfo();
        updateConnectionUi(client.isAuthenticated());
        status("已填入 F2z 110 Max DIS 2401 灯效包；按原版双确认流程写入。");
        reportView.append("\n\n[F2Z LIGHTING] generated"
                + "\nname=" + entry.name
                + "\nsize=" + entry.bytes.length
                + "\nsha256=" + entry.sha256
                + "\nconfig=" + entry.summary);
        new AppDialog.Builder(this)
                .setTitle("F2Z 灯效包已填入本地 DIS")
                .setMessage("目标车型：F2z 110 Max（0KDK）/ DIS 2401 半彩屏"
                        + "\n文件：" + entry.name
                        + "\n大小：" + String.format(Locale.US, "%,d", entry.bytes.length) + " B"
                        + "\n配置：" + entry.summary
                        + "\n\n此包不适用于 F2z 110 v865 或其他车型/屏幕版本。写入前请再次核对实车型号，并准备原厂恢复固件。")
                .setPositiveButton("知道了", null)
                .show();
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
                        selectedDisFirmwareF2zLightingOnly = false;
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
            status("请先完成车辆认证。");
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
        boolean f2zLightingPackage = !tft
                && (selectedDisFirmwareF2zLightingOnly
                || (name != null && name.startsWith("F2Z110MAX_DIS2401_")));
        if (f2zLightingPackage && !isF2z110MaxProfile()) {
            status("F2Z DIS 2401 灯效包仅适用于 F2z 110 Max，已阻止写入。");
            return;
        }
        String target = tft ? "TFT 显示屏" : "DIS 仪表控制器";
        if (tft) {
            TftOtaRequest request = new TftOtaRequest(firmware, "TFT 固件", selectedTftFirmwareSha256);
            new AppDialog.Builder(this)
                    .setTitle("确认写入 TFT 固件")
                    .setMessage(
                            "目标：" + target
                                    + "\n文件：" + name
                                    + "\n大小：" + String.format(Locale.US, "%,d", firmware.length) + " B"
                                    + "\n\nWi-Fi 高速模式走车机官方 P2P 热点 TCP（16868 端口，128 包窗口），约 10～30 秒完成；无 Wi-Fi 车型可选蓝牙兼容模式。"
                                    + "\n写入期间保持车辆上电，不要锁车。"
                    )
                    .setPositiveButton(
                            "WIFI",
                            (dialog, which) -> showFinalFirmwareConfirmation(
                                    "TFT 显示屏（Wi-Fi 高速）",
                                    () -> {
                                        otaInProgress = true;
                                        updateConnectionUi(true);
                                        startTftWifiOta(request);
                                    }
                            )
                    )
                    .setNeutralButton(
                            "蓝牙",
                            (dialog, which) -> showFinalFirmwareConfirmation(
                                    "TFT 显示屏（蓝牙）",
                                    () -> {
                                        otaInProgress = true;
                                        updateConnectionUi(true);
                                        startTftOta(request);
                                    }
                            )
                    )
                    .setNegativeButton("取消", null)
                    .show();
            return;
        }
        new AppDialog.Builder(this)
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
                                    startDisOta(firmware, "DIS 固件");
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
            case FZ3_110_DIS_STOCK_SHA256:
                return "Fz3 110 DIS v14.1.11 原厂";
            case FZ3_110_DIS_SPEED_SHA256:
                return "Fz3 110 DIS v14.1.11 速度解锁";
            case MZ3_30_SPEED_TOGGLE_SHA256:
                return "MZ3 30 可控速度显示固件";
            case "7b1fe3e991e46bd17ae0f5bfd817efcaa00b94a4c895b58752c1e3742321e6f5":
                return "DIS 原厂 v601";
            case "896707acff852ba2c8902ad6c9b424690130e72b3b2f5094ea0f0b3939b99973":
                return "DIS 速度解锁固件";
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
            case NZMIX_DIS_V314_STOCK_SHA256:
                return "NZMIX DIS V1.3.14 原厂";
            case NZMIX_DIS_BOOST_SHA256:
                return "NZMIX DIS " + NZMIX_DIS_BOOST_LABEL + "（第三方用户上传）";
            case F90M_DIS_STOCK_SHA256:
                return "F90M / Fz110 / 老款 FZMix DIS V2.5.11 原厂";
            case F90M_DIS_SPEED_SHA256:
                return "F90M / Fz110 / 老款 FZMix DIS V2.5.11 解速";
            case VZMIX_DIS_STOCK_SHA256:
                return "VZ MIX DIS v3.2.7 原厂（第三方用户上传）";
            case VZMIX_DIS_SPEED_SHA256:
                return "VZ MIX DIS v3.2.7 解速（第三方用户上传）";
            case MZ1_30_DIS_STOCK_SHA256:
                return "MZ1 30 DIS v2.0.4 原厂（第三方用户上传）";
            case MZ1_30_DIS_SPEED_SHA256:
                return "MZ1 30 DIS v2.0.4 解速 + KW（第三方用户上传）";
            case MMAX110_MK2_DIS_STOCK_SHA256:
                return "MMax110MK2 DIS 原厂";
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
        new AppDialog.Builder(this)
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
        if (!client.isAuthenticated()) {
            status("请先完成车辆认证。");
            return;
        }
        if (otaInProgress) {
            status("已有固件操作正在执行。");
            return;
        }
        String message = "目标：DIS 仪表控制器\n\n"
                + (isNzMixProfile()
                ? "NZMIX DIS V1.3.14 原厂固件由用户提供，尚未进行实车刷写验证。\n\n"
                : isF90mProfile()
                ? "F90M / Fz110 / 老款 FZMix DIS V2.5.11 原厂固件由用户提供，尚未进行实车刷写验证。\n\n"
                : isMmax110Mk2Profile()
                ? "MMax110MK2 DIS 原厂固件由用户提供，尚未进行实车刷写验证。\n\n"
                : (isVzMixProfile() || isMz1Profile())
                ? operationProfileLabel() + " 原厂固件，第三方用户上传，尚未进行实车刷写验证。\n\n"
                : "")
                + "写入期间保持车辆上电，不要锁车或断开蓝牙。";
        new AppDialog.Builder(this)
                .setTitle("确认恢复固件")
                .setMessage(message)
                .setPositiveButton(
                        "继续",
                        (dialog, which) -> showFinalFirmwareConfirmation(
                                "DIS 仪表控制器",
                                this::executeDisStockOta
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
            status("请先完成车辆认证。");
            return;
        }
        if (otaInProgress) {
            status("已有固件操作正在执行。");
            return;
        }
        String message = "目标：DIS 仪表控制器\n\n"
                + "仅用于 F2Z 被 MZ2024 DIS 引导层拒绝 raw F2ZVCU 的情况。\n"
                + "救砖包外层为 RAW MZMIXVC1，内部 F2Z v865 载荷保持不变。\n\n"
                + "写入期间保持车辆上电，不要锁车或断开蓝牙。";
        new AppDialog.Builder(this)
                .setTitle("确认写入 F2Z救砖固件")
                .setMessage(message)
                .setPositiveButton(
                        "继续",
                        (dialog, which) -> showFinalFirmwareConfirmation(
                                "DIS 仪表控制器",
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
        if (!hasDisSpeedFirmwareForSelection()) {
            status("当前车型暂无独立的 DIS 解速固件。");
            return;
        }
        if (!client.isAuthenticated()) {
            status("请先完成车辆认证。");
            return;
        }
        if (otaInProgress) {
            status("已有固件操作正在执行。");
            return;
        }
        boolean candidate = isMzMax2025Profile();
        boolean nzmix = isNzMixProfile();
        boolean f90m = isF90mProfile();
        boolean vzmix = isVzMixProfile();
        boolean mz1 = isMz1Profile();
        String thirdPartySpeedLabel = mz1 ? "解速 + KW 固件" : "解速固件";
        String message = candidate
                ? "目标：MZMAX2025 DIS v3.1.5\n\n"
                + "拾贰提供的候选固件，未经实车验证。静态逆向显示它绕过一条 25099 阈值分支，"
                + "但保留另一条配置限幅路径，不能视为完整速度解锁固件。\n\n"
                + "写入期间保持车辆上电，不要锁车或断开蓝牙。"
                : nzmix
                ? "目标：NZMIX DIS V1.3.14 displayv4\n\n"
                + "Zeus 提供的第三方用户上传固件。当前仅完成文件哈希校验，固件封装格式和目标板兼容性尚未确认。\n"
                + "写入前请确认车辆与 NZMIX DIS 目标一致。\n\n"
                + "写入期间保持车辆上电，不要锁车或断开蓝牙。"
                : f90m
                ? "目标：F90M / Fz110 / 老款 FZMix DIS v2.5.11\n\n"
                + "第三方用户上传的速度解锁固件。固件封装校验通过，但具体车型、目标板兼容性及实车刷写结果尚未确认。\n"
                + "写入前请确认车辆 DIS 型号与此固件相符。\n\n"
                + "写入期间保持车辆上电，不要锁车或断开蓝牙。"
                : (vzmix || mz1)
                ? "目标：" + operationProfileLabel() + "\n\n"
                + thirdPartySpeedLabel + "由第三方用户上传，尚未进行实车刷写验证。\n"
                + "写入前请确认车辆 DIS 型号与此固件相符。\n\n"
                + "写入期间保持车辆上电，不要锁车或断开蓝牙。"
                : "目标：DIS 仪表控制器\n\n"
                + "此固件只解除仪表速度显示上限，"
                + "不包含时间电压、灯条或其他显示修改。\n\n"
                + "写入期间保持车辆上电，不要锁车或断开蓝牙。";
        new AppDialog.Builder(this)
                .setTitle(candidate
                        ? "确认写入候选显示分支固件"
                        : nzmix
                        ? "确认写入 NZMIX V1.3.14 显示固件"
                        : f90m
                        ? "确认写入 F90M / Fz110 / 老款 FZMix 速度固件"
                        : (vzmix || mz1)
                        ? "确认写入 " + selectedFirmware + " " + thirdPartySpeedLabel
                        : "确认写入速度解锁固件")
                .setMessage(message)
                .setPositiveButton(
                        "继续",
                        (dialog, which) -> showFinalFirmwareConfirmation(
                                "DIS 仪表控制器",
                                () -> loadAndStartDisOta(
                                        speedAssetForSelection(),
                                        speedSha256ForSelection(),
                                        candidate
                                                ? selectedFirmware + " 显示分支候选固件"
                                                : nzmix
                                                ? "NZMIX DIS V1.3.14 displayv4 固件"
                                                : (vzmix || mz1)
                                                ? selectedFirmware + " " + thirdPartySpeedLabel
                                                : selectedFirmware + " 速度解锁固件",
                                        disEncryptedSizeForSelection()
                                )
                        )
                )
                .setNegativeButton("取消", null)
                .show();
    }

    private void confirmDisNzMixBoostOta() {
        if (!canWriteNzMixBoost(client.isAuthenticated())) {
            status("请连接并认证车辆，选择 NZMIX 方案后再写入。");
            return;
        }
        new AppDialog.Builder(this)
                .setTitle("确认写入 NZMIX " + NZMIX_DIS_BOOST_LABEL)
                .setMessage("目标：NZMIX DIS 仪表控制器\n\n"
                        + "第三方用户上传的固件，尚未进行实车刷写验证。\n"
                        + "写入期间保持车辆上电，不要锁车或断开蓝牙。")
                .setPositiveButton("继续", (dialog, which) -> showFinalFirmwareConfirmation(
                        "NZMIX DIS 仪表控制器",
                        () -> {
                            if (!canWriteNzMixBoost(client.isAuthenticated())) {
                                status("车辆连接或车型方案已变化，未写入固件。");
                                return;
                            }
                            loadAndStartDisOta(NZMIX_DIS_BOOST_ASSET, NZMIX_DIS_BOOST_SHA256,
                                    "NZMIX " + NZMIX_DIS_BOOST_LABEL, NZMIX_DIS_SIZE);
                        }
                ))
                .setNegativeButton("取消", null)
                .show();
    }

    private void confirmDisMz3ToggleOta() {
        if (!isMz3Profile()) {
            status("可控速度显示固件仅用于 MZ3 30。");
            return;
        }
        if (!client.isAuthenticated()) {
            status("请先完成车辆认证。");
            return;
        }
        if (otaInProgress) {
            status("已有固件操作正在执行。");
            return;
        }
        String message = "目标：MZ3 30 DIS 仪表控制器\n\n"
                + "这份固件可以在 NinebotDebug App 里实时调整是否解锁速度显示限制，默认不解锁。\n"
                + "切换状态写入仪表非易失存储，掉电保持；随时可通过本页勾选框开启或恢复原厂 25 km/h 表显。\n\n"
                + "写入期间保持车辆上电，不要锁车或断开蓝牙。";
        new AppDialog.Builder(this)
                .setTitle("确认写入 MZ3 30 可控速度显示固件")
                .setMessage(message)
                .setPositiveButton(
                        "继续",
                        (dialog, which) -> showFinalFirmwareConfirmation(
                                "DIS 仪表控制器",
                                () -> loadAndStartDisOta(
                                        MZ3_30_SPEED_TOGGLE_ASSET,
                                        MZ3_30_SPEED_TOGGLE_SHA256,
                                        "MZ3 30 可控速度显示固件",
                                        MZ3_30_SPEED_TOGGLE_ENCRYPTED_SIZE
                                )
                        )
                )
                .setNegativeButton("取消", null)
                .show();
    }

    private boolean isConnectedMz3Vehicle() {
        if (!client.isAuthenticated() || currentIdentity == null) {
            return false;
        }
        String serial = currentIdentity.serial;
        if (serial == null || serial.length() < 4) {
            return false;
        }
        String code = serial.substring(0, 4).toUpperCase(Locale.US);
        return "4LDA".equals(code) || "4LDB".equals(code);
    }

    private void updateMz3SpeedSectionUi(boolean authenticated) {
        if (mz3SpeedSection == null || mz3SpeedUnlockCheck == null) {
            return;
        }
        boolean show = authenticated && isConnectedMz3Vehicle();
        mz3SpeedSection.setVisibility(show ? View.VISIBLE : View.GONE);
        mz3SpeedUnlockCheck.setEnabled(show && !otaInProgress && !lightCommandInProgress);
        if (!show) {
            mz3SpeedLastUnlocked = false;
            setMz3SpeedCheckSilently(false);
            if (mz3SpeedStatusView != null) {
                mz3SpeedStatusView.setText("连接 MZ3 30 后将自动读取当前速度显示状态（点击刷新）");
            }
        }
    }

    private void setMz3SpeedCheckSilently(boolean checked) {
        if (mz3SpeedUnlockCheck == null) {
            return;
        }
        mz3SpeedCheckProgrammatic = true;
        try {
            mz3SpeedUnlockCheck.setChecked(checked);
        } finally {
            mz3SpeedCheckProgrammatic = false;
        }
    }

    private void refreshMz3SpeedUnlockState() {
        if (!client.isAuthenticated() || !isConnectedMz3Vehicle() || otaInProgress || lightCommandInProgress) {
            return;
        }
        lightCommandInProgress = true;
        updateConnectionUi(true);
        if (mz3SpeedStatusView != null) {
            mz3SpeedStatusView.setText("正在读取 DIS[0xFE] 当前状态…");
        }
        client.readMz3SpeedUnlock().whenComplete((state, error) -> runOnUiThread(() -> {
            lightCommandInProgress = false;
            if (error != null) {
                if (mz3SpeedStatusView != null) {
                    mz3SpeedStatusView.setText("读取失败（点击重试）：" + safeMessage(error));
                }
                reportView.append("\n[MZ3 SPEED] read failed: " + safeMessage(error));
            } else {
                mz3SpeedLastUnlocked = state.unlocked;
                setMz3SpeedCheckSilently(state.unlocked);
                if (mz3SpeedStatusView != null) {
                    mz3SpeedStatusView.setText(String.format(
                            Locale.US,
                            "当前状态：%s（DIS[0xFE]=0x%04X · 掉电保存，点击刷新）",
                            state.unlocked ? "已解锁实际速度显示" : "默认不解锁（原厂 25 km/h 表显）",
                            state.rawValue & 0xFFFF
                    ));
                }
                reportView.append(String.format(
                        Locale.US,
                        "\n[MZ3 SPEED] read DIS[0xFE]=0x%04X unlocked=%s",
                        state.rawValue & 0xFFFF,
                        state.unlocked
                ));
            }
            updateConnectionUi(client.isAuthenticated());
        }));
    }

    private void applyMz3SpeedUnlock(boolean unlock) {
        if (!client.isAuthenticated() || !isConnectedMz3Vehicle()) {
            setMz3SpeedCheckSilently(mz3SpeedLastUnlocked);
            return;
        }
        if (otaInProgress || lightCommandInProgress) {
            setMz3SpeedCheckSilently(mz3SpeedLastUnlocked);
            status("已有操作正在执行，请稍候。");
            return;
        }
        lightCommandInProgress = true;
        updateConnectionUi(true);
        if (mz3SpeedStatusView != null) {
            mz3SpeedStatusView.setText(unlock
                    ? "正在写入 DIS[0xFE]=0x5A01（开启真实速度显示）…"
                    : "正在写入 DIS[0xFE]=0x5A00（恢复原厂 25 km/h 表显）…");
        }
        client.setMz3SpeedUnlock(unlock).whenComplete((state, error) -> runOnUiThread(() -> {
            lightCommandInProgress = false;
            if (error != null) {
                setMz3SpeedCheckSilently(mz3SpeedLastUnlocked);
                String msg = safeMessage(error);
                if (mz3SpeedStatusView != null) {
                    mz3SpeedStatusView.setText("切换失败（点击刷新）：" + msg);
                }
                status("MZ3 30 速度显示切换失败：" + msg);
                reportView.append("\n[MZ3 SPEED] write failed: " + msg);
            } else {
                mz3SpeedLastUnlocked = state.unlocked;
                setMz3SpeedCheckSilently(state.unlocked);
                if (mz3SpeedStatusView != null) {
                    mz3SpeedStatusView.setText(String.format(
                            Locale.US,
                            "当前状态：%s（DIS[0xFE]=0x%04X · 掉电保存，点击刷新）",
                            state.unlocked ? "已解锁实际速度显示" : "默认不解锁（原厂 25 km/h 表显）",
                            state.rawValue & 0xFFFF
                    ));
                }
                status(state.unlocked
                        ? "MZ3 30 已解锁实际速度显示（掉电保存）"
                        : "MZ3 30 已恢复原厂 25 km/h 速度表显（掉电保存）");
                reportView.append(String.format(
                        Locale.US,
                        "\n[MZ3 SPEED] set unlocked=%s confirmed DIS[0xFE]=0x%04X",
                        state.unlocked,
                        state.rawValue & 0xFFFF
                ));
            }
            updateConnectionUi(client.isAuthenticated());
        }));
    }

    private void executeDisStockOta() {
        otaInProgress = true;
        updateConnectionUi(true);
        String asset;
        String expectedSha256;
        try {
            asset = stockAssetForSelection();
            expectedSha256 = stockSha256ForSelection();
        } catch (IllegalStateException error) {
            otaInProgress = false;
            updateConnectionUi(client.isAuthenticated());
            status(error.getMessage());
            return;
        }
        loadAndStartDisOta(
                asset,
                expectedSha256,
                "DIS 原厂固件",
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
        String[] options = {"128B 稳定模式（推荐）", "224B 高速模式（实验）"};
        int selected = disFastTransport ? 1 : 0;
        new AppDialog.Builder(this)
                .setTitle("选择 DIS 传输模式")
                .setMessage("刷写前可以切换分包大小。当前默认使用已验证的 128B 模式。")
                .setSingleChoiceItems(options, selected, (dialog, which) -> {
                    disFastTransport = which == 1;
                    dialog.dismiss();
                    beginDisOta(firmware, kind, disFastTransport);
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void beginDisOta(byte[] firmware, String kind, boolean fastTransport) {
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
        client.startDisOta(firmware, isF90mProfile(), fastTransport, new VehicleBleClient.DisOtaListener() {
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
        Throwable detailed = null;
        while (cause.getCause() != null) {
            String candidate = cause.getMessage();
            if (candidate != null
                    && (candidate.contains("DIS IAP") || candidate.contains("BLE GATT"))) {
                detailed = cause;
            }
            cause = cause.getCause();
        }
        String message = detailed != null && detailed.getMessage() != null
                ? detailed.getMessage()
                : cause.getMessage() == null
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
        new AppDialog.Builder(this)
                .setTitle("写入 " + PBreathFirmware.LABEL)
                .setMessage(
                        "MZMIX2024 / ACM32F403 / DIS v601\n\n"
                                + "P 档、行车灯与功率触发灯效，支持 1–10 Hz 爆闪。\n"
                                + "需配套刷写 " + MzMixPowerPanelFirmware.LABEL + "。\n"
                                + "请确认本车仪表型号一致。"
                )
                .setPositiveButton("写入 DIS", (dialog, which) -> loadAndStartDisOta(
                        PBreathFirmware.ASSET,
                        PBreathFirmware.SHA256,
                        "MZMIX2024 " + PBreathFirmware.LABEL,
                        PBreathFirmware.SIZE
                ))
                .setNegativeButton("取消", null)
                .show();
    }

    private void showTftWallpaper() {
        final long epoch = tftMzMixConnectionEpoch;
        if (!mzMixTftReady(epoch)) return;
        new AppDialog.Builder(this)
                .setTitle("TFT 首页背景")
                .setMessage("从相册选择图片后，可以拖动和缩放取景。会替换原厂随心小窗里的自定义图。")
                .setPositiveButton("选择图片", (dialog, which) -> {
                    if (!mzMixTftReady(epoch)) return;
                    wallpaperPickerEpoch = epoch;
                    if (!TftWallpaperAdjustActivity.openAlbum(this, REQUEST_TFT_WALLPAPER)) {
                        status("没有可用的相册。");
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void uploadTftWallpaper(Uri uri) {
        uploadTftWallpaper(uri, 0.5f, 0.5f, 1f);
    }

    private void uploadTftWallpaper(Uri uri, float centerX, float centerY, float zoom) {
        long epoch = wallpaperPickerEpoch;
        if (!mzMixTftReady(epoch)) return;
        tftWallpaperInProgress = true;
        lightCommandInProgress = true;
        updateConnectionUi(true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        AppDialog dialog = new AppDialog.Builder(this)
                .setTitle("TFT 首页背景")
                .setMessage("正在处理图片…")
                .setCancelable(false)
                .create();
        tftWallpaperDialog = dialog;
        dialog.show();
        new Thread(() -> {
            try {
                byte[] image = TftWallpaperImage.read(getContentResolver(), uri, centerX, centerY, zoom);
                runOnUiThread(() -> {
                    if (!wallpaperUiActive(epoch)) return;
                    client.uploadTftWallpaper(image, (stage, percent) -> runOnUiThread(() -> {
                        if (wallpaperUiActive(epoch)) dialog.setMessage(stage + " · " + percent + "%");
                    })).whenComplete((ignored, error) -> runOnUiThread(() -> finishTftWallpaper(epoch, error)));
                });
            } catch (Exception error) {
                runOnUiThread(() -> finishTftWallpaper(epoch, error));
            }
        }, "tft-wallpaper-image").start();
    }

    private boolean wallpaperUiActive(long epoch) {
        return epoch == tftMzMixConnectionEpoch && tftWallpaperInProgress && !isFinishing() && !isDestroyed();
    }

    private void finishTftWallpaper(long epoch, Throwable error) {
        if (!wallpaperUiActive(epoch)) return;
        tftWallpaperInProgress = false;
        lightCommandInProgress = false;
        closeTftWallpaper();
        updateConnectionUi(client.isAuthenticated());
        String message = "图片已保存。可在 TFT 设置中切换首页背景。";
        if (error != null) message = error instanceof IOException ? error.getMessage() : safeMessage(error);
        new AppDialog.Builder(this)
                .setTitle(error == null ? "背景已更新" : "背景更新失败")
                .setMessage(message)
                .setPositiveButton("关闭", null)
                .show();
    }

    private void closeTftWallpaper() {
        AppDialog dialog = tftWallpaperDialog;
        tftWallpaperDialog = null;
        if (dialog != null) {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            dialog.dismiss();
        }
    }

    private void showDisplayCap() {
        if (!FIRMWARE_MZMIX_V1.equals(selectedFirmware) || !client.isAuthenticated()
                || otaInProgress || lightCommandInProgress || client.isOtaInProgress()) {
            status("请先完成车辆认证并等待当前操作结束。");
            return;
        }
        final long epoch = ++displayCapEpoch;
        displayCapCommandInProgress = true;
        lightCommandInProgress = true;
        updateConnectionUi(true);
        displayCapButton.setText("修复仪表25显示漏洞\n正在读取…");
        client.readDisplayCap().whenComplete((enabled, error) -> runOnUiThread(() -> {
            if (epoch != displayCapEpoch || isFinishing() || isDestroyed()) return;
            displayCapCommandInProgress = false;
            lightCommandInProgress = false;
            updateConnectionUi(client.isAuthenticated());
            if (error != null || !client.isAuthenticated()) {
                lastDisplayCap = null;
                renderDisplayCap();
                if (client.isAuthenticated()) status("未收到仪表显示修复回执，请使用配套灯效固件。");
                return;
            }
            lastDisplayCap = enabled;
            renderDisplayCap();
            if (!displayCapScreenActive || !FIRMWARE_MZMIX_V1.equals(selectedFirmware)) return;
            displayCapDialog = new AppDialog.Builder(this)
                    .setTitle("修复仪表25显示漏洞")
                    .setMessage("开启取消25显示上限；重启后关闭。")
                    .setSingleChoiceItems(new String[]{"关闭 · 最高25 km/h", "开启 · 无显示上限"}, enabled ? 1 : 0,
                            (dialog, which) -> {
                                displayCapDialog = null;
                                if ((which == 1) != enabled) applyDisplayCap(which == 1);
                            })
                    .setNegativeButton("取消", null)
                    .create();
            final AppDialog opened = displayCapDialog;
            opened.setOnDismissListener(dialog -> {
                if (displayCapDialog == opened) displayCapDialog = null;
            });
            opened.show();
        }));
    }

    private void applyDisplayCap(boolean enabled) {
        if (!client.isAuthenticated() || otaInProgress || lightCommandInProgress
                || client.isOtaInProgress() || !FIRMWARE_MZMIX_V1.equals(selectedFirmware)) return;
        final long epoch = ++displayCapEpoch;
        displayCapCommandInProgress = true;
        lightCommandInProgress = true;
        updateConnectionUi(true);
        displayCapButton.setText("修复仪表25显示漏洞\n正在设置…");
        client.setDisplayCap(enabled).whenComplete((actual, error) -> runOnUiThread(() -> {
            if (epoch != displayCapEpoch || isFinishing() || isDestroyed()) return;
            displayCapCommandInProgress = false;
            lightCommandInProgress = false;
            lastDisplayCap = error == null && client.isAuthenticated() ? actual : null;
            renderDisplayCap();
            updateConnectionUi(client.isAuthenticated());
            if (error == null && client.isAuthenticated()) {
                status(actual ? "修复已开启 · 无显示上限" : "修复已关闭 · 最高25 km/h");
            } else if (client.isAuthenticated()) {
                status("未确认写入结果，点击重新读取。");
            }
        }));
    }

    private void renderDisplayCap() {
        if (displayCapButton != null) displayCapButton.setText("修复仪表25显示漏洞\n"
                + (lastDisplayCap == null ? "点击读取" : lastDisplayCap ? "已开启 · 无显示上限" : "已关闭 · 最高25 km/h"));
    }

    private void closeDisplayCapDialog() {
        AppDialog opened = displayCapDialog;
        displayCapDialog = null;
        if (opened != null) opened.dismiss();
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
                status("未读取到 F5 功率峰值回执，请确认已写入配套 v12 固件。");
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
                    message = "未收到兼容固件回执；请确认已写入本页配套灯效 / 功率峰值 v12 固件。";
                }
                status(name + "操作失败：" + message);
                reportView.append("\n[DIS Lighting] 失败：" + message);
            }
        }));
    }

    private void confirmTftOta() {
        if (!hasTftFirmwareForSelection()) {
            status("当前固件型号暂无 TFT 固件。");
            return;
        }
        if (!client.isAuthenticated()) {
            status("请先完成车辆认证。");
            return;
        }
        if (otaInProgress) {
            status("已有固件操作正在执行。");
            return;
        }
        String message = "目标：TFT 显示屏\n\n"
                + (isFz330Profile()
                ? "FZ330 彩屏仪表原厂固件 v2.5.15；离线固件检查通过，尚未进行实车刷写验证。\n\n"
                : "")
                + (isFz3110Profile()
                ? "Fz3 110 彩屏仪表原厂固件 v607（内部版本 v2.5.15，与内置 v607 资产逐字节一致）。\n\n"
                : "")
                + (isMzMax2025Profile()
                ? "MZMAX2025 v607 载荷与应用现有 v607 TFT 资产逐字节相同；外层云端封装已剥除。"
                + "该载荷静态匹配，未做 MZMAX2025 实车验证。\n\n"
                : "")
                + "仪表支持 Wi-Fi 时可选 Wi-Fi 写入；不支持或 Wi-Fi 连接失败时可选蓝牙写入。\n"
                + "写入期间保持车辆上电，不要锁车。";
        new AppDialog.Builder(this)
                .setTitle("确认恢复固件")
                .setMessage(message)
                .setPositiveButton(
                        "WIFI",
                        (dialog, which) -> showFinalFirmwareConfirmation(
                                "TFT 显示屏（Wi-Fi 高速）",
                                () -> executeTftOta(true)
                        )
                )
                .setNeutralButton(
                        "蓝牙",
                        (dialog, which) -> showFinalFirmwareConfirmation(
                                "TFT 显示屏（蓝牙）",
                                () -> executeTftOta(false)
                        )
                )
                .setNegativeButton("取消", null)
                .show();
    }

    private void confirmTftMz3EggOta() {
        if (!isMz3Profile()) {
            status("MZ3 30 彩蛋功能 TFT 固件仅用于 MZ3 30。");
            return;
        }
        if (!client.isAuthenticated()) {
            status("请先完成车辆认证。");
            return;
        }
        if (otaInProgress) {
            status("已有固件操作正在执行。");
            return;
        }
        String message = "目标：MZ3 30 TFT 显示屏（v607 / v2.5.15）\n\n"
                + "在车机「设置」菜单第 3 项新增「彩蛋功能」开关，与 DIS[0xFE] 双向实时同步；\n"
                + "请先刷入配套的 MZ3 30 可控速度显示 DIS 固件，否则开关不会生效。\n"
                + "本包为 3 分区安全更新（不修改 Recovery），可选择 Wi-Fi 或蓝牙写入。";
        new AppDialog.Builder(this)
                .setTitle("确认写入 MZ3 30 彩蛋功能 TFT 固件")
                .setMessage(message)
                .setPositiveButton(
                        "WIFI",
                        (dialog, which) -> showFinalFirmwareConfirmation(
                                "MZ3 30 TFT 彩蛋功能固件（Wi-Fi 高速）",
                                () -> executeTftOta(
                                        MZ3_30_TFT_EGG_ASSET,
                                        MZ3_30_TFT_EGG_SHA256,
                                        "MZ3 30 TFT 彩蛋功能固件 v607",
                                        MZ3_30_TFT_EGG_ENCRYPTED_SIZE,
                                        true
                                )
                        )
                )
                .setNeutralButton(
                        "蓝牙",
                        (dialog, which) -> showFinalFirmwareConfirmation(
                                "MZ3 30 TFT 彩蛋功能固件（蓝牙）",
                                () -> executeTftOta(
                                        MZ3_30_TFT_EGG_ASSET,
                                        MZ3_30_TFT_EGG_SHA256,
                                        "MZ3 30 TFT 彩蛋功能固件 v607",
                                        MZ3_30_TFT_EGG_ENCRYPTED_SIZE,
                                        false
                                )
                        )
                )
                .setNegativeButton("取消", null)
                .show();
    }

    private void executeTftOta(boolean preferWifi) {
        executeTftOta(
                tftAssetForSelection(),
                tftSha256ForSelection(),
                isF2z110Profile()
                        ? "F2z 110 TFT v342 临时固件"
                        : isFz330Profile()
                        ? "FZ330 TFT 原厂固件 v2.5.15"
                        : isFz3110Profile()
                        ? "Fz3 110 TFT 原厂固件 v607"
                        : isMzMax2025Profile()
                        ? "MZMAX2025 TFT v607 共用载荷"
                        : isMz3Profile()
                        ? "MZ3 30 TFT v607 原厂固件"
                        : "TFT 原厂固件",
                tftEncryptedSizeForSelection(),
                preferWifi
        );
    }

    private void updateMzMixMenuTftButtons(boolean connected) {
        boolean visible = FIRMWARE_MZMIX_V1.equals(selectedFirmware);
        boolean enabled = visible && connected && client.isAuthenticated()
                && !pairingInProgress && !otaInProgress && !lightCommandInProgress
                && !client.isOtaInProgress();
        if (tftMzMixMenuButton != null) {
            tftMzMixMenuButton.setVisibility(visible ? View.VISIBLE : View.GONE);
            tftMzMixMenuButton.setEnabled(enabled);
        }
        if (tftMzMixMenuNotice != null) {
            tftMzMixMenuNotice.setVisibility(visible ? View.VISIBLE : View.GONE);
        }
    }

    private boolean mzMixTftReady(long connectionEpoch) {
        if (!FIRMWARE_MZMIX_V1.equals(selectedFirmware)) {
            status("该 TFT 固件仅适用于 MZMIX2024。");
            return false;
        }
        if (connectionEpoch != tftMzMixConnectionEpoch || !client.isAuthenticated() || pairingInProgress) {
            status("请重新连接认证后选择固件。");
            return false;
        }
        if (otaInProgress || lightCommandInProgress || client.isOtaInProgress()) {
            status("请等待当前操作完成。");
            return false;
        }
        return !isFinishing() && !isDestroyed();
    }

    private void confirmMzMixMenuTftOta() {
        final long connectionEpoch = tftMzMixConnectionEpoch;
        if (!mzMixTftReady(connectionEpoch)) return;
        String firmwareLabel = "MZMIX2024 " + MzMixPowerPanelFirmware.LABEL;
        new AppDialog.Builder(this)
                .setTitle(firmwareLabel)
                .setMessage("TFT v341 菜单固件，支持电压、电流、功率显示与车辆设置。\n\n"
                        + "需配套刷写 " + PBreathFirmware.LABEL + "，才能使用车辆设置与档位联动。")
                .setPositiveButton("WIFI", (dialog, which) -> showFinalFirmwareConfirmation(
                        firmwareLabel + "（Wi-Fi）",
                        () -> executeMzMixMenuTftOta(true, connectionEpoch)))
                .setNeutralButton("蓝牙", (dialog, which) -> showFinalFirmwareConfirmation(
                        firmwareLabel + "（蓝牙）",
                        () -> executeMzMixMenuTftOta(false, connectionEpoch)))
                .setNegativeButton("取消", null)
                .show();
    }

    private void executeMzMixMenuTftOta(boolean preferWifi, long connectionEpoch) {
        if (!mzMixTftReady(connectionEpoch)) return;
        executeTftOta(MzMixPowerPanelFirmware.ASSET, MzMixPowerPanelFirmware.SHA256,
                "MZMIX2024 " + MzMixPowerPanelFirmware.LABEL,
                MzMixPowerPanelFirmware.SIZE, preferWifi, connectionEpoch);
    }

    private void executeTftOta(
            String asset,
            String expectedSha256,
            String kind,
            int expectedSize,
            boolean preferWifi
    ) {
        executeTftOta(asset, expectedSha256, kind, expectedSize, preferWifi, null);
    }

    private void executeTftOta(
            String asset,
            String expectedSha256,
            String kind,
            int expectedSize,
            boolean preferWifi,
            Long mzMixConnectionEpoch
    ) {
        otaInProgress = true;
        updateConnectionUi(true);
        status("正在读取并校验内置 " + kind + " 固件…");
        reportView.append("\n\n[TFT OTA] loading " + kind + " mode=" + (preferWifi ? "wifi" : "ble"));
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
                TftOtaRequest request = new TftOtaRequest(firmware, kind, sha256);
                runOnUiThread(() -> {
                    if (mzMixConnectionEpoch != null && (isFinishing() || isDestroyed()
                            || !FIRMWARE_MZMIX_V1.equals(selectedFirmware)
                            || mzMixConnectionEpoch != tftMzMixConnectionEpoch
                            || !client.isAuthenticated())) {
                        otaInProgress = false;
                        updateConnectionUi(client.isAuthenticated());
                        status("连接或车型已改变，请重新选择固件。");
                        return;
                    }
                    if (preferWifi) {
                        startTftWifiOta(request);
                    } else {
                        startTftOta(request);
                    }
                });
            } catch (Exception error) {
                runOnUiThread(() -> finishTftOtaWithError(error));
            }
        }, "tft-ota-loader").start();
    }

    private void startTftWifiOta(TftOtaRequest request) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && checkSelfPermission(Manifest.permission.NEARBY_WIFI_DEVICES)
                != PackageManager.PERMISSION_GRANTED) {
            pendingWifiOta = request;
            otaInProgress = false;
            wifiOtaInProgress = false;
            updateConnectionUi(client.isAuthenticated());
            status("Wi-Fi 写入需要“附近 Wi-Fi 设备”权限，等待授权…");
            requestPermissions(
                    new String[]{Manifest.permission.NEARBY_WIFI_DEVICES},
                    REQUEST_WIFI_PERMISSION
            );
            return;
        }
        wifiOtaInProgress = true;
        byte[] firmware = request.firmware;
        String kind = request.kind;
        showOtaProgress(kind + ".bin", firmware.length);
        status("TFT Wi-Fi OTA：正在通过蓝牙读取车机热点信息（0xE3/0xEB/0xEF）…");
        reportView.append(
                "\n[TFT WIFI OTA] reading Wi-Fi credentials via BLE\n"
                        + "kind=" + kind + "\n"
                        + "size=" + firmware.length + "\n"
                        + "target=0x23\n"
                        + "transport=wifi-p2p-tcp:" + TftWifiOtaClient.TCP_PORT
        );
        client.readTftWifiInfo().whenComplete((wifiInfo, credError) -> runOnUiThread(() -> {
            if (credError != null) {
                finishTftWifiOtaWithFallback(request, credError);
                return;
            }
            status("已获取车机热点 " + wifiInfo.ssid + "，正在建立 Wi-Fi 高速通道…");
            reportView.append(
                    "\n[TFT WIFI OTA] ssid=" + wifiInfo.ssid
                            + " ip=" + wifiInfo.ip + ":" + TftWifiOtaClient.TCP_PORT
            );
            tftWifiOtaClient.startWifiOta(
                    this,
                    wifiInfo,
                    firmware,
                    new VehicleBleClient.TftOtaListener() {
                        @Override
                        public void onStage(String message) {
                            runOnUiThread(() -> {
                                status(message);
                                reportView.append("\n[TFT WIFI OTA] " + message);
                            });
                        }

                        @Override
                        public void onProgress(int percent, int packetIndex, int packetCount) {
                            runOnUiThread(() -> {
                                updateOtaProgress(
                                        "TFT Wi-Fi OTA",
                                        percent,
                                        packetIndex,
                                        packetCount
                                );
                                status(
                                        "TFT Wi-Fi OTA " + percent + "%  ("
                                                + packetIndex + "/" + packetCount + ")"
                                );
                            });
                        }
                    }
            ).whenComplete((unused, wifiError) -> runOnUiThread(() -> {
                if (wifiError == null) {
                    wifiOtaInProgress = false;
                    otaInProgress = false;
                    updateConnectionUi(client.isAuthenticated());
                    finishOtaProgress(true, "完成 · Wi-Fi 校验通过并已发送重启");
                    status("TFT Wi-Fi 高速 OTA 完成，等待仪表重启刷写。");
                    reportView.append("\n[TFT WIFI OTA] completed: " + kind);
                    showTftGearBridgeReminder(request);
                } else {
                    wifiOtaInProgress = false;
                    finishTftWifiOtaWithFallback(request, wifiError);
                }
            }));
        }));
    }

    private void finishTftWifiOtaWithFallback(TftOtaRequest request, Throwable error) {
        wifiOtaInProgress = false;
        finishTftOtaWithError(error);
        if (isFinishing() || isDestroyed() || !client.isAuthenticated()) {
            return;
        }
        String message = safeMessage(error);
        new AppDialog.Builder(this)
                .setTitle("Wi-Fi 高速写入未完成")
                .setMessage(
                        "原因：" + message
                                + "\n\n如果该车型不支持 Wi-Fi 热点或热点连接失败，可改用蓝牙兼容模式继续写入。"
                )
                .setPositiveButton("改用蓝牙写入", (dialog, which) -> {
                    otaInProgress = true;
                    updateConnectionUi(true);
                    startTftOta(request);
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    private void startTftOta(TftOtaRequest request) {
        byte[] firmware = request.firmware;
        String kind = request.kind;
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
                showTftGearBridgeReminder(request);
            } else {
                finishTftOtaWithError(error);
            }
        }));
    }

    private void showTftGearBridgeReminder(TftOtaRequest request) {
        if (!request.gearBridgeFirmware || isFinishing() || isDestroyed()) return;
        new AppDialog.Builder(this)
                .setTitle("TFT 写入完成 · 档位联动提示")
                .setMessage("TFT 固件校验通过，已发送重启指令。"
                        + "要用档位键切换 TFT 菜单选项，还需要刷入 MZMIX2024 配套的 "
                        + PBreathFirmware.LABEL + "，由 DIS 把升档、降档按键信号传给 TFT。\n\n"
                        + "1. 保持车辆上电，等仪表重启并恢复显示，再连接蓝牙并完成车辆认证。\n\n"
                        + "2. 打开底部「固件」，选择「MZMIX2024」，点「"
                        + PBreathFirmware.LABEL + "」。如果本车已经刷过该配套版本，可以跳过这一步。\n\n"
                        + "3. 等 DIS 写入完成并重启后，让车辆保持静止，在 TFT 菜单里按升档、降档键，确认选项能上下切换。")
                .setPositiveButton("知道了", null)
                .show();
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
            // Reconcile the initial BLE name with the vehicle's serial only once, before pairing.
            if (currentIdentity == null && (isF90mProfile() || VehicleModelCatalog.isF90mSerial(identity.serial))) {
                selectFirmwareForVehicle(identity.serial);
            }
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
                status("请点击“配对认证”继续。");
            } else {
                status("请点击“配对认证”完成连接。");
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
            status("认证成功，已就绪");
            reportView.append(
                    "\n\nAUTHENTICATION: OK\n[DIS OTA / ROLLBACK] READY"
                            + "\n[TFT OTA / ROLLBACK] READY"
            );
            if (isConnectedMz3Vehicle() && selectedTftFirmware == null) {
                refreshMz3SpeedUnlockState();
            }
        });
    }

    @Override
    public void onDisconnected(String reason) {
        runOnUiThread(() -> {
            tftMzMixConnectionEpoch++;
            displayCapEpoch++;
            if (displayCapCommandInProgress || tftWallpaperInProgress) lightCommandInProgress = false;
            tftWallpaperInProgress = false;
            closeTftWallpaper();
            displayCapCommandInProgress = false;
            lastDisplayCap = null;
            renderDisplayCap();
            closeDisplayCapDialog();
            if (powerDiagnosticDialog != null) powerDiagnosticDialog.connectionStopped(reason);
            if (powerPeakDialog != null) powerPeakDialog.connectionStopped(reason);
            if (!wifiOtaInProgress) {
                otaInProgress = false;
            }
            updateConnectionUi(false);
            if (!wifiOtaInProgress) {
                status(reason);
            }
        });
    }

    private void updateConnectionUi(boolean connected) {
        boolean authenticated = connected && client.isAuthenticated();
        renderConnectionPill(connected, authenticated);
        if (statusDotView != null) {
            statusDotView.setTextColor(connected
                    ? AppUi.ACCENT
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
                && ("连接你的九号".contentEquals(deviceNameView.getText()) || !connected)) {
            deviceNameView.setText(connected ? "Ninebot 车辆" : "连接你的九号");
        }
        if (deviceMetaView != null) {
            if (authenticated) {
                deviceMetaView.setText(
                        "SN " + client.maskedSerial() + " · BLE 已认证"
                );
            } else if (connected) {
                deviceMetaView.setText("BLE 已连接 · 正在读取车辆身份");
            } else {
                deviceMetaView.setText("开启蓝牙，发现附近车辆");
            }
        }
        boolean canScan = !connected
                && !otaInProgress
                && !lightCommandInProgress
                && scanSession == null;
        scanButton.setEnabled(canScan);
        unfilteredScanButton.setEnabled(canScan);
        disconnectButton.setEnabled(connected && !otaInProgress && !lightCommandInProgress);
        boolean pBreathReady = connected
                && client.isAuthenticated()
                && FIRMWARE_MZMIX_V1.equals(selectedFirmware)
                && !otaInProgress
                && !lightCommandInProgress;
        pBreathColorButton.setEnabled(pBreathReady);
        runningLightButton.setEnabled(pBreathReady);
        powerDiagnosticButton.setEnabled(pBreathReady);
        displayCapButton.setEnabled(pBreathReady);
        if (tftWallpaperButton != null) {
            tftWallpaperButton.setEnabled(pBreathReady && !client.isOtaInProgress());
        }
        pBreathFirmwareButton.setEnabled(
                pBreathReady && hasPBreathFirmwareAsset()
        );
        if (f2zLightingFirmwareButton != null) {
            f2zLightingFirmwareButton.setEnabled(!otaInProgress && !lightCommandInProgress);
        }
        firmwareSelector.setEnabled(!otaInProgress && !lightCommandInProgress);
        firmwareDropdown.setEnabled(!otaInProgress && !lightCommandInProgress);
        disStockButton.setEnabled(
                connected
                        && client.isAuthenticated()
                        && !otaInProgress
                        && !lightCommandInProgress
        );
        disSpeedButton.setEnabled(
                connected
                        && client.isAuthenticated()
                        && hasDisSpeedFirmwareForSelection()
                        && !otaInProgress
                        && !lightCommandInProgress
        );
        disNzMixBoostButton.setEnabled(canWriteNzMixBoost(authenticated));
        disF2zRescueButton.setEnabled(
                connected
                        && client.isAuthenticated()
                        && isF2z110Profile()
                        && !otaInProgress
                        && !lightCommandInProgress
        );
        if (disMz3ToggleButton != null) {
            disMz3ToggleButton.setEnabled(
                    connected
                            && client.isAuthenticated()
                            && isMz3Profile()
                            && !otaInProgress
                            && !lightCommandInProgress
            );
        }
        if (tftMz3EggButton != null) {
            tftMz3EggButton.setEnabled(
                    connected
                            && client.isAuthenticated()
                            && isMz3Profile()
                            && !otaInProgress
                            && !lightCommandInProgress
            );
        }
        tftStockButton.setEnabled(
                connected
                        && client.isAuthenticated()
                        && hasTftFirmwareForSelection()
                        && !otaInProgress
                        && !lightCommandInProgress
        );
        updateMzMixMenuTftButtons(connected);
        selectDisFirmwareButton.setEnabled(
                !otaInProgress && !lightCommandInProgress
        );
        writeSelectedDisButton.setEnabled(
                connected
                        && client.isAuthenticated()
                        && selectedDisFirmware != null
                        && !otaInProgress
                        && !lightCommandInProgress
        );
        selectTftFirmwareButton.setEnabled(
                !otaInProgress && !lightCommandInProgress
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
            if (f2zLightingFirmwareButton != null) {
                f2zLightingFirmwareButton.setEnabled(false);
            }
            disStockButton.setEnabled(false);
            disSpeedButton.setEnabled(false);
            disF2zRescueButton.setEnabled(false);
            if (disMz3ToggleButton != null) {
                disMz3ToggleButton.setEnabled(false);
            }
            if (tftMz3EggButton != null) {
                tftMz3EggButton.setEnabled(false);
            }
            tftStockButton.setEnabled(false);
            selectDisFirmwareButton.setEnabled(!otaInProgress);
            writeSelectedDisButton.setEnabled(false);
            selectTftFirmwareButton.setEnabled(!otaInProgress);
            writeSelectedTftButton.setEnabled(false);
            if (!wifiOtaInProgress) {
                otaInProgress = false;
            }
            lightCommandInProgress = false;
        }
        updateMz3SpeedSectionUi(authenticated);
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
        progressDetailView.setTextColor(success ? AppUi.TEXT : AppUi.ERROR);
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
        return new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION};
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_ENABLE_BLUETOOTH) {
            boolean unfiltered = pendingBluetoothScanUnfiltered;
            pendingBluetoothScanUnfiltered = false;
            if (resultCode == RESULT_OK && adapter != null && adapter.isEnabled()) {
                startScan(unfiltered);
            } else {
                status("蓝牙仍未开启，无法搜索车辆。");
            }
            return;
        }
        if (requestCode == REQUEST_F2Z_LIGHTING_FIRMWARE) {
            if (resultCode == RESULT_OK) {
                applyGeneratedF2ZFirmware(F2ZFirmwareHandoff.take());
            }
            return;
        }
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        if (requestCode == REQUEST_TFT_WALLPAPER) {
            Intent adjust = new Intent(this, TftWallpaperAdjustActivity.class)
                    .setData(data.getData());
            startActivityForResult(adjust, REQUEST_TFT_WALLPAPER_ADJUST);
            return;
        }
        if (requestCode == REQUEST_TFT_WALLPAPER_ADJUST) {
            Uri uri = data.getData();
            float centerX = data.getFloatExtra(TftWallpaperAdjustActivity.EXTRA_CENTER_X, 0.5f);
            float centerY = data.getFloatExtra(TftWallpaperAdjustActivity.EXTRA_CENTER_Y, 0.5f);
            float zoom = data.getFloatExtra(TftWallpaperAdjustActivity.EXTRA_ZOOM, 1f);
            uploadTftWallpaper(uri, centerX, centerY, zoom);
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
        if (requestCode == REQUEST_WIFI_PERMISSION) {
            TftOtaRequest request = pendingWifiOta;
            pendingWifiOta = null;
            if (request == null) {
                return;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    && checkSelfPermission(Manifest.permission.NEARBY_WIFI_DEVICES)
                    == PackageManager.PERMISSION_GRANTED
                    && client.isAuthenticated()) {
                otaInProgress = true;
                updateConnectionUi(true);
                startTftWifiOta(request);
            } else {
                status("未授予附近 Wi-Fi 设备权限，Wi-Fi 写入未启动。");
                if (client.isAuthenticated() && !isFinishing() && !isDestroyed()) {
                    new AppDialog.Builder(this)
                            .setTitle("Wi-Fi 权限未授权")
                            .setMessage("可以改用蓝牙兼容模式写入 TFT 固件。")
                            .setPositiveButton(
                                    "改用蓝牙写入",
                                    (dialog, which) -> showFinalFirmwareConfirmation(
                                            "TFT 显示屏（蓝牙）",
                                            () -> {
                                                otaInProgress = true;
                                                updateConnectionUi(true);
                                                startTftOta(request);
                                            }
                                    )
                            )
                            .setNegativeButton("取消", null)
                            .show();
                }
            }
            return;
        }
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
    protected void onResume() {
        super.onResume();
        displayCapScreenActive = true;
    }

    @Override
    protected void onPause() {
        displayCapScreenActive = false;
        if (scanSession != null) scanSession.close();
        closeDisplayCapDialog();
        closePowerDiagnostic();
        closePowerPeak();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        tftMzMixConnectionEpoch++;
        displayCapEpoch++;
        closeTftWallpaper();
        closeDisplayCapDialog();
        closePowerDiagnostic();
        closePowerPeak();
        if (scanSession != null) scanSession.close();
        handler.removeCallbacksAndMessages(null);
        client.close();
        super.onDestroy();
    }

    private final class VehicleScan extends ScanCallback {
        private final BluetoothLeScanner scanner;
        private final boolean unfiltered;
        private final Runnable finish = this::finish;
        private final Map<String, ScanHit> hits = new LinkedHashMap<>();
        private final Map<String, TextView> rows = new LinkedHashMap<>();
        private final LinearLayout results = AppUi.column(VehicleHandshakeActivity.this);
        private final TextView scanStatus;
        private final AppDialog dialog;
        private boolean running;

        VehicleScan(BluetoothLeScanner scanner, boolean unfiltered) {
            this.scanner = scanner;
            this.unfiltered = unfiltered;
            LinearLayout content = AppUi.column(VehicleHandshakeActivity.this);
            scanStatus = AppUi.text(VehicleHandshakeActivity.this,
                    "正在扫描附近的蓝牙设备…", 14, AppUi.MUTED);
            content.addView(scanStatus);
            content.addView(results);
            dialog = new AppDialog.Builder(VehicleHandshakeActivity.this)
                    .setTitle(unfiltered ? "全部 BLE 设备" : "选择 Ninebot 车辆")
                    .setView(content)
                    .setNegativeButton("关闭", null)
                    .create();
            dialog.setOnDismissListener(ignored -> close());
        }

        void start() {
            scanButton.setEnabled(false);
            unfilteredScanButton.setEnabled(false);
            status(unfiltered ? "正在扫描全部 BLE 设备…" : "正在扫描附近车辆…");
            dialog.show();
            ScanSettings settings = new ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                    .setReportDelay(0L)
                    .build();
            running = true;
            try {
                scanner.startScan(null, settings, this);
                handler.postDelayed(finish, SCAN_DURATION_MS);
            } catch (SecurityException error) {
                finishWithMessage("BLE 扫描权限被系统拒绝，请检查蓝牙扫描权限。");
            } catch (IllegalStateException error) {
                finishWithMessage("BLE 扫描器暂不可用，请确认蓝牙已开启。");
            }
        }

        private void finish() {
            if (!running) return;
            if (!unfiltered && rows.size() == 1) {
                select(rows.keySet().iterator().next());
                return;
            }
            if (rows.isEmpty()) {
                finishWithMessage(unfiltered
                        ? "未发现 BLE 设备，请确认蓝牙已开启并靠近设备。"
                        : "未发现车辆主蓝牙，请靠近车辆后重试。");
                return;
            }
            finishWithMessage("扫描完成，共发现 " + rows.size() + " 台设备。");
        }

        private void finishWithMessage(String message) {
            stop();
            status(message);
            scanStatus.setText(message);
        }

        private void select(String address) {
            if (scanSession != this) return;
            ScanHit hit = hits.get(address);
            if (hit == null || !rows.containsKey(address)) return;
            close();
            connect(hit);
        }

        void close() {
            if (scanSession != this) return;
            scanSession = null;
            if (running) status("已停止蓝牙扫描。");
            stop();
            scanButton.setEnabled(true);
            unfilteredScanButton.setEnabled(true);
            if (dialog.isShowing()) dialog.dismiss();
        }

        private void stop() {
            if (!running) return;
            running = false;
            handler.removeCallbacks(finish);
            try {
                scanner.stopScan(this);
            } catch (SecurityException | IllegalStateException ignored) {
            }
        }

        private void updateResult(ScanResult result) {
            if (!running) return;
            BluetoothDevice device = result.getDevice();
            String address = device.getAddress();
            ScanHit existing = hits.get(address);
            ScanRecord record = result.getScanRecord();
            String name = record == null ? null : record.getDeviceName();
            if ((name == null || name.trim().isEmpty()) && existing != null) {
                name = existing.advertisedName;
            }
            if (name == null || name.trim().isEmpty()) {
                try {
                    name = device.getName();
                } catch (SecurityException ignored) {
                }
            }
            String trimmedName = (name == null || name.trim().isEmpty()) ? null : name.trim();
            LinkedHashSet<UUID> serviceSet = new LinkedHashSet<>();
            LinkedHashSet<Integer> manufacturerSet = new LinkedHashSet<>();
            if (existing != null) {
                serviceSet.addAll(existing.services);
                manufacturerSet.addAll(existing.manufacturerIds);
            }
            if (record != null) {
                if (record.getServiceUuids() != null) {
                    record.getServiceUuids().forEach(
                            parcelUuid -> serviceSet.add(parcelUuid.getUuid())
                    );
                }
                android.util.SparseArray<byte[]> data = record.getManufacturerSpecificData();
                for (int index = 0; index < data.size(); index++) {
                    manufacturerSet.add(data.keyAt(index));
                }
            }
            int rssi = result.getRssi();
            if (existing != null && Math.abs(rssi - existing.rssi) < 4
                    && Objects.equals(trimmedName, existing.advertisedName)
                    && serviceSet.size() == existing.services.size()
                    && manufacturerSet.size() == existing.manufacturerIds.size()) {
                return;
            }
            ScanHit hit = new ScanHit(device, trimmedName, rssi,
                    new ArrayList<>(serviceSet), new ArrayList<>(manufacturerSet));
            hits.put(address, hit);

            TextView row = rows.get(address);
            if (!unfiltered && !hit.isVehicleCandidate()) {
                if (row != null) results.removeView(rows.remove(address));
                return;
            }
            if (row == null) {
                row = AppUi.button(VehicleHandshakeActivity.this, hit.inventoryLabel(), false);
                row.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                row.setOnClickListener(view -> select(address));
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
                params.topMargin = dp(8);
                rows.put(address, row);
                results.addView(row, params);
            } else {
                row.setText(hit.inventoryLabel());
            }
        }

        @Override
        public void onScanResult(int callbackType, ScanResult result) {
            runOnUiThread(() -> updateResult(result));
        }

        @Override
        public void onBatchScanResults(List<ScanResult> results) {
            runOnUiThread(() -> {
                for (ScanResult result : results) updateResult(result);
            });
        }

        @Override
        public void onScanFailed(int errorCode) {
            runOnUiThread(() -> {
                if (running) {
                    finishWithMessage("BLE 扫描启动失败，错误码：" + errorCode);
                }
            });
        }
    }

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

    private static final class TftOtaRequest {
        final byte[] firmware;
        final String kind;
        final boolean gearBridgeFirmware;

        TftOtaRequest(byte[] firmware, String kind, String sha256) {
            this.firmware = firmware;
            this.kind = kind;
            gearBridgeFirmware = MzMixPowerPanelFirmware.SHA256.equalsIgnoreCase(sha256)
                    || MzMixPowerPanelFirmware.PLAIN_SHA256.equalsIgnoreCase(sha256);
        }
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
            String displayName = advertisedName == null ? "(unnamed)"
                    : VehicleModelCatalog.visibleDeviceName(advertisedName);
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

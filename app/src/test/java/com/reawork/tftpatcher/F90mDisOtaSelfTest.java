package com.reawork.tftpatcher;

import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Locale;

public final class F90mDisOtaSelfTest {
    private static final String F90M_SPEED_ASSET = "F90M_DIS_v2_5_11_speed.bin";
    private static final String F90M_SPEED_SHA256 =
            "a55c25797249abb41282b1095c1d096d46562d8d8e8e663c3e4d99c56ea9a12c";
    private static final String F90M_POWER_ASSET =
            "F90M_DIS_v2_5_11_speed_power_km.bin";
    private static final String F90M_POWER_SHA256 =
            "0439174f95eb1185069886b45414d396f0d264f7b8d0c57d1c84c57fe8b2048f";
    private static final String F90M_STOCK_ASSET = "F90M_DIS_v2_5_11_stock.bin";
    private static final String F90M_STOCK_SHA256 =
            "f81b55eac73154d1d172dd04fd499adad5d2af99d95bb5639476117db5721e17";
    private static final int F90M_DIS_SIZE = 103_688;
    private static final int F90M_DIS_POWER_SIZE = 104_144;

    private static int assertions;

    public static void main(String[] args) throws Exception {
        String serial14 = "N9DF0000001234";
        String serial15 = "N9DF00000001234";
        VehicleModelCatalog.Match match = VehicleModelCatalog.find(serial14);
        require(match != null, "N9DF serial matches catalog");
        require("N9DF".equals(match.code), "N9DF code preserved");
        require("F90M".equals(match.displayName), "F90M display name");
        require("F90M".equals(VehicleModelCatalog.scanLabel(serial14)), "scan label omits prefix");
        require(VehicleModelCatalog.isKnownSerial(serial14), "14-char N9DF serial known");
        require(VehicleModelCatalog.isKnownSerial(serial15), "15-char N9DF serial known");
        require("****1234".equals(VehicleModelCatalog.visibleDeviceName(serial14)), "mask 14-char serial");
        require("****1234".equals(VehicleModelCatalog.visibleDeviceName(serial15)), "mask 15-char serial");
        require("****".equals(VehicleModelCatalog.visibleDeviceName(" n9df ")), "hide short prefix");
        require(!VehicleModelCatalog.isF90mSerial("N9DX0000000000"), "do not guess unverified prefixes");
        require("Fz3 110 (36DB)".equals(VehicleModelCatalog.scanLabel("36DB0000000000")), "other scan label");
        require("36DB0000000000".equals(VehicleModelCatalog.visibleDeviceName("36DB0000000000")),
                "other device name unchanged");

        Path assets = assetsDir(args);
        byte[] speedEnc = checkAsset(assets, F90M_SPEED_ASSET, F90M_DIS_SIZE, F90M_SPEED_SHA256);
        byte[] powerEnc = checkAsset(assets, F90M_POWER_ASSET, F90M_DIS_POWER_SIZE, F90M_POWER_SHA256);
        byte[] stockEnc = checkAsset(assets, F90M_STOCK_ASSET, F90M_DIS_SIZE, F90M_STOCK_SHA256);

        verifyFraming("speed", speedEnc);
        verifyFraming("power", powerEnc);
        verifyFraming("stock", stockEnc);

        System.out.println("F90mDisOtaSelfTest PASS (" + assertions + " assertions)");
    }

    private static void verifyFraming(String tag, byte[] firmware) throws Exception {
        for (int mtu : new int[]{185, 239, 240, 517}) {
            DisOtaPlan profile = new DisOtaPlan(firmware, mtu, true, null);
            DisOtaPlan serial = new DisOtaPlan(firmware, mtu, false, " n9df0000000000 ");
            DisOtaPlan other = new DisOtaPlan(firmware, mtu, false, "36DB0000000000");

            require(profile.locked && serial.locked && !other.locked, tag + " profile/serial lock MTU=" + mtu);
            require(!profile.fast && !serial.fast, tag + " F90M never enters 224B fast mode MTU=" + mtu);
            int expectedPackets = (firmware.length + 127) / 128;
            require(profile.packetCount() == expectedPackets && serial.packetCount() == expectedPackets,
                    tag + " " + expectedPackets + " packets");
            require(packetDigest(profile).equals(packetDigest(serial)), tag + " profile vs serial identical framing");
            verifyStandard128Packets(tag, firmware, profile);

            require(other.fast == (mtu >= 240), tag + " non-F90M keeps MTU policy");
            int expectedOtherPackets = other.fast ? expectedFastPackets(firmware.length) : expectedPackets;
            require(other.packetCount() == expectedOtherPackets, tag + " non-F90M packet count");
            if (other.fast) {
                verifyFast224Reassembly(tag, firmware, other);
            } else {
                verifyStandard128Packets(tag, firmware, other);
            }
        }
    }

    private static void verifyStandard128Packets(String tag, byte[] firmware, DisOtaPlan plan) {
        int total = plan.packetCount();
        int tailLen = firmware.length % 128; // 103688 % 128 = 8
        ByteArrayOutputStream raw = new ByteArrayOutputStream(total * 128);
        for (int i = 0; i < total; i++) {
            byte[] pkt = plan.packet(i);
            require(pkt.length == 128, tag + " std packet length == 128 at #" + i);
            raw.write(pkt, 0, pkt.length);
            if (i == total - 1) {
                byte[] expectedTail = Arrays.copyOfRange(firmware, firmware.length - tailLen, firmware.length);
                require(Arrays.equals(Arrays.copyOfRange(pkt, 0, tailLen), expectedTail), tag + " std tail bytes");
                for (int j = tailLen; j < 128; j++) {
                    require(pkt[j] == 0, tag + " std tail zero-pad @" + j);
                }
            }
        }
        require(Arrays.equals(Arrays.copyOf(raw.toByteArray(), firmware.length), firmware),
                tag + " std prefix reassembly exact");
    }

    private static int expectedFastPackets(int length) {
        int count = 0;
        for (int offset = 0; offset < length; ) {
            count++;
            int sectorRemaining = 4096 - (offset % 4096);
            offset += Math.min(224, Math.min(sectorRemaining, length - offset));
        }
        return count;
    }

    private static void verifyFast224Reassembly(String tag, byte[] firmware, DisOtaPlan plan) {
        ByteArrayOutputStream raw = new ByteArrayOutputStream(firmware.length);
        int offset = 0;
        for (int i = 0; i < plan.packetCount(); i++) {
            byte[] pkt = plan.packet(i);
            int sectorRem = 4096 - (offset % 4096);
            int expectedLen = Math.min(224, Math.min(sectorRem, firmware.length - offset));
            require(pkt.length == expectedLen, tag + " fast packet length at #" + i);
            raw.write(pkt, 0, pkt.length);
            offset += pkt.length;
        }
        require(offset == firmware.length && Arrays.equals(raw.toByteArray(), firmware),
                tag + " fast 224B exact reassembly");
    }

    private static String packetDigest(DisOtaPlan plan) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        for (int i = 0; i < plan.packetCount(); i++) {
            byte[] payload = plan.packet(i);
            digest.update((byte) payload.length);
            digest.update(payload);
        }
        return hex(digest.digest());
    }

    private static byte[] checkAsset(Path assets, String name, int expectedSize, String expectedSha256)
            throws Exception {
        Path file = assets.resolve(name);
        require(Files.isRegularFile(file), "asset exists: " + name);
        byte[] firmware = Files.readAllBytes(file);
        require(firmware.length == expectedSize, "asset size " + expectedSize + ": " + name);
        String sha256 = hex(MessageDigest.getInstance("SHA-256").digest(firmware));
        require(expectedSha256.equals(sha256), "asset sha256: " + name);
        return firmware;
    }

    private static Path assetsDir(String[] args) {
        if (args.length > 0) {
            return Path.of(args[0]);
        }
        Path root = Path.of(System.getProperty("user.dir"));
        Path candidate = root.resolve("app/src/main/assets");
        if (Files.isDirectory(candidate)) {
            return candidate;
        }
        candidate = root.resolve("src/main/assets");
        if (Files.isDirectory(candidate)) {
            return candidate;
        }
        throw new IllegalStateException("assets directory not found; run from repo root or app/, or pass its path as args[0]");
    }

    private static String hex(byte[] value) {
        StringBuilder b = new StringBuilder(value.length * 2);
        for (byte x : value) {
            b.append(String.format(Locale.US, "%02x", x & 0xFF));
        }
        return b.toString();
    }

    private static void require(boolean value, String label) {
        assertions++;
        if (!value) {
            throw new AssertionError(label);
        }
    }
}

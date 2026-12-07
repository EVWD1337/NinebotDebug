package com.reawork.tftpatcher;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Locale;

public final class Cz90FirmwareSelfTest {
    private static final int CZ90_DIS_ENCRYPTED_SIZE = 438024;
    private static int assertions;

    public static void main(String[] args) throws Exception {
        VehicleModelCatalog.Match match = VehicleModelCatalog.find("0MDAB2422J35130");
        require(match != null, "0MDA serial matches catalog");
        require("0MDA".equals(match.code), "0MDA code preserved");
        require("Cz90".equals(match.displayName), "Cz90 display name");
        require("Cz90 (0MDA)".equals(VehicleModelCatalog.scanLabel("0MDAB2422J35130")), "scan label");
        require(VehicleModelCatalog.isKnownSerial("0MDAB2422J35130"), "15-char 0MDA serial known");
        require(VehicleModelCatalog.find("0mdab2422j35130") != null, "lowercase serial normalized");
        require(!VehicleModelCatalog.isKnownSerial("0MDAB2422J3513"), "14-char serial rejected");
        require(!VehicleModelCatalog.isKnownSerial("0MDA"), "short serial rejected");
        require(VehicleModelCatalog.find("ZZZZB2422J35130") == null, "unknown code rejected");
        require(VehicleModelCatalog.find(null) == null, "null serial rejected");

        Path assets = assetsDir(args);
        byte[] stock = checkAsset(assets, "CZ90_DIS_v1323_stock.bin",
                "9d214c1871fc2f4217e8e72eb7333d0ec6d1dfb6f70e89661e22c0fe2106c88d");
        byte[] speed = checkAsset(assets, "CZ90_DIS_v1323_speed.bin",
                "657e0498c52c3b9372eb41b84afc8543b04ec82545c63aaaa23d6df0c9bae927");
        require(!MessageDigest.isEqual(stock, speed), "speed image differs from stock");
        System.out.println("Cz90FirmwareSelfTest PASS (" + assertions + " assertions)");
    }

    private static byte[] checkAsset(Path assets, String name, String expectedSha256) throws Exception {
        Path file = assets.resolve(name);
        require(Files.isRegularFile(file), "asset exists: " + name);
        byte[] firmware = Files.readAllBytes(file);
        require(firmware.length == CZ90_DIS_ENCRYPTED_SIZE, "asset size 438024: " + name);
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
        StringBuilder b = new StringBuilder();
        for (byte x : value) b.append(String.format(Locale.US, "%02x", x & 255));
        return b.toString();
    }

    private static void require(boolean value, String label) {
        assertions++;
        if (!value) throw new AssertionError(label);
    }
}
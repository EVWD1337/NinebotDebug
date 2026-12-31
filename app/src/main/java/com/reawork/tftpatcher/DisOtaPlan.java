package com.reawork.tftpatcher;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** DIS transport framing. Independent of whether the selected image has a lighting patch. */
final class DisOtaPlan {
    private static final int STANDARD = 128;
    private static final int FAST = 224;
    private static final int SECTOR = 4096;
    private static final int FAST_MIN_MTU = 240; // 224 + 13 (Enc2) + 3 (ATT)

    final boolean locked;
    final boolean fast;
    private final byte[] firmware;
    private final List<Integer> offsets = new ArrayList<>();

    DisOtaPlan(byte[] firmware, int mtu, boolean f90mProfile, String serial, boolean fastRequested) {
        this.firmware = firmware;
        // F90M advances the key only at a packet boundary divisible by 1024.
        locked = f90mProfile || VehicleModelCatalog.isF90mSerial(serial);
        fast = fastRequested && !locked && mtu >= FAST_MIN_MTU;
        int limit = fast ? FAST : STANDARD;
        for (int offset = 0; offset < firmware.length; ) {
            offsets.add(offset);
            int remaining = Math.min(SECTOR - offset % SECTOR, firmware.length - offset);
            offset += Math.min(limit, remaining);
        }
    }

    int packetCount() {
        return offsets.size();
    }

    int offset(int index) {
        return offsets.get(index);
    }

    byte[] packet(int index) {
        int start = offsets.get(index);
        int end = index + 1 < offsets.size() ? offsets.get(index + 1) : firmware.length;
        // copyOfRange zero-pads only the final short standard packet. CRC uses the original bytes.
        return Arrays.copyOfRange(firmware, start, fast ? end : start + STANDARD);
    }
}

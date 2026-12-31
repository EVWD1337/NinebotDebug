package com.reawork.tftpatcher;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.zip.Adler32;

public final class TftWallpaperProtocolSelfTest {
    private static int checks;

    private TftWallpaperProtocolSelfTest() { }

    public static void main(String[] args) throws Exception {
        int[] pixels = new int[TftWallpaperProtocol.WIDTH * TftWallpaperProtocol.HEIGHT];
        for (int i = 0; i < pixels.length; i++) {
            if (i < pixels.length / 3) pixels[i] = 0xff0000;
            else if (i < pixels.length * 2 / 3) pixels[i] = 0x00ff00;
            else pixels[i] = 0x0000ff;
        }
        byte[] encoded = TftWallpaperProtocol.pack(pixels);
        check(encoded.length == 22184, "payload length");
        check(Arrays.equals(Arrays.copyOfRange(encoded, 0, 8), new byte[]{'N', 'B', 'G', '1', 120, 0, (byte) 145, 0}),
                "image format and dimensions");
        check(le(encoded, 12, 2) == 0 && le(encoded, 12 + 510, 2) == 0xffff, "RGB565 palette endpoints");
        check(le(encoded, 12 + 224 * 2, 2) == 0xf800 && (encoded[524] & 255) == 224, "red stripe");
        check(le(encoded, 12 + 28 * 2, 2) == 0x07e0 && (encoded[524 + pixels.length / 2] & 255) == 28, "green stripe");
        check(le(encoded, 12 + 3 * 2, 2) == 0x001f && encoded[17923] == 3, "blue stripe");
        Adler32 sum = new Adler32();
        sum.update(encoded, 12, 17912);
        check((int) sum.getValue() == le(encoded, 8, 4), "adler32");
        byte[] tail = Arrays.copyOfRange(encoded, 22180, 22184);
        check(Arrays.equals(tail, ascii("NBG!")), "completion marker");
        for (int offset = 17924; offset < 22180; offset++) {
            if (encoded[offset] != 0) throw new AssertionError("padding");
        }
        check(Arrays.equals(TftWallpaperProtocol.tunnelFrame(0x8A, 5, ascii("NBG1?!")),
                hex("5AA50A3E0170F7578A05064E4247313F21")), "exact outgoing F7 envelope");
        byte[] tunneledAck = hex("5AA50A013E71F7578A05064E4247314F4B");
        check(TftWallpaperProtocol.isTunnelReply(tunneledAck, 0x8A, 6), "exact incoming F7 envelope");
        check(Arrays.equals(TftWallpaperProtocol.unwrapTunnelReply(tunneledAck, 0x8A, 6), ascii("NBG1OK")),
                "unwrap inner response");
        rejectEnvelope(tunneledAck, 0x77, 6, "wrong original command");
        rejectEnvelope(tunnelReply(0x8A, 0, ascii("NBG1OK")), 0x8A, 6, "wrong control response index");
        rejectEnvelope(tunneledAck, 0x8A, 4, "wrong wrapped length");
        for (int command : new int[]{0x76, 0x77, 0x78}) {
            byte[] data = command == 0x76 ? new byte[11] : command == 0x77 ? new byte[4] : new byte[0];
            byte[] ack = tunnelReply(command, 0, data);
            check(TftWallpaperProtocol.isTunnelReply(ack, command, data.length),
                    "native response-index mapping " + command);
            check(Arrays.equals(TftWallpaperProtocol.unwrapTunnelReply(ack, command, data.length), data),
                    "native response unwrap " + command);
            rejectEnvelope(tunnelReply(command, 3, data), command, data.length,
                    "reject request window index echoed as ACK " + command);
        }
        int[] outerFields = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10};
        for (int field : outerFields) {
            byte[] malformed = tunneledAck.clone();
            malformed[field] ^= 1;
            check(!TftWallpaperProtocol.isTunnelReply(malformed, 0x8A, 6),
                    "reject altered F7 field " + field);
        }
        byte[] longChunk = TftWallpaperProtocol.tunnelFrame(0x77, 3, new byte[128]);
        check(longChunk.length == 139 && (longChunk[2] & 255) == 132, "wrapped 128-byte chunk fits one BLE frame");

        FakeLink link = new FakeLink();
        TftWallpaperProtocol.upload(link, encoded);
        check(link.polls == 2 && link.sequence == 174 && link.finished && link.activated && !link.aborted,
                "handshake, windowed transfer, finish, activation");
        check(Arrays.equals(encoded, link.uploaded.toByteArray()), "data replay");
        check(Arrays.equals(MessageDigest.getInstance("MD5").digest(encoded), link.beginDigest), "native integrity record");

        FakeLink oldFirmware = new FakeLink();
        oldFirmware.compatible = false;
        expectFailure(oldFirmware, encoded);
        check(oldFirmware.polls == 0 && oldFirmware.sequence == 0 && !oldFirmware.aborted, "incompatible firmware is untouched");
        FakeLink lostPacket = new FakeLink();
        lostPacket.losePacket = true;
        expectFailure(lostPacket, encoded);
        check(lostPacket.aborted && !lostPacket.activated && !lostPacket.finished, "bad ACK aborts before finish");
        FakeLink corrupt = new FakeLink();
        corrupt.valid = false;
        expectFailure(corrupt, encoded);
        check(corrupt.finished && corrupt.aborted && !corrupt.activated, "validation failure aborts");

        byte[] reply = hex("5AA50A013E71F7578A05064E4247314F4B");
        check(TftWallpaperProtocol.isTunnelReply(reply, 0x8a, 6), "exact TFT response through DIS");
        reply[4] = 0x23;
        check(!TftWallpaperProtocol.isTunnelReply(reply, 0x8a, 6), "wrong destination ignored");
        if (args.length == 1) Files.write(Path.of(args[0]), encoded);
        System.out.println("TftWallpaperProtocolSelfTest PASS (" + checks + " assertions)");
    }

    private static byte[] ascii(String s) {
        return s.getBytes(StandardCharsets.US_ASCII);
    }

    private static int le(byte[] value, int offset, int length) {
        int number = 0;
        for (int i = 0; i < length; i++) number |= (value[offset + i] & 255) << (8 * i);
        return number;
    }

    private static byte[] hex(String value) {
        byte[] result = new byte[value.length() / 2];
        for (int index = 0; index < result.length; index++) {
            result[index] = (byte) Integer.parseInt(value.substring(index * 2, index * 2 + 2), 16);
        }
        return result;
    }

    private static void check(boolean ok, String name) {
        checks++;
        if (!ok) throw new AssertionError(name);
    }

    private static byte[] tunnelReply(int command, int index, byte[] data) {
        byte[] body = TftWallpaperProtocol.tunnelRequest(command, index, data);
        byte[] frame = new byte[body.length + 7];
        frame[0] = 0x5a;
        frame[1] = (byte) 0xa5;
        frame[2] = (byte) body.length;
        frame[3] = 1;
        frame[4] = 0x3e;
        frame[5] = 0x71;
        frame[6] = (byte) TftWallpaperProtocol.F7_INDEX;
        System.arraycopy(body, 0, frame, 7, body.length);
        return frame;
    }

    private static void rejectEnvelope(byte[] frame, int command, int length, String name) {
        check(!TftWallpaperProtocol.isTunnelReply(frame, command, length), name);
        try {
            TftWallpaperProtocol.unwrapTunnelReply(frame, command, length);
            throw new AssertionError(name + " was accepted");
        } catch (IllegalArgumentException expected) {
            checks++;
        }
    }

    private static void expectFailure(FakeLink link, byte[] image) throws Exception {
        try {
            TftWallpaperProtocol.upload(link, image);
            throw new AssertionError("Expected upload to fail");
        } catch (IOException expected) {
            checks++;
        }
    }

    private static final class FakeLink implements TftWallpaperProtocol.Transport {
        final ByteArrayOutputStream uploaded = new ByteArrayOutputStream();
        boolean compatible = true, valid = true, losePacket;
        boolean finished, activated, aborted;
        int polls, sequence;
        byte[] beginDigest;

        @Override public void progress(String stage, int percent) { }
        @Override public void pause(int milliseconds) { }

        @Override public byte[] request(int command, int index, byte[] data, int responseLength) {
            switch (command) {
                case 0x8a:
                    check(index == 5 && responseLength == 6, "control frame shape");
                    switch (new String(data, StandardCharsets.US_ASCII)) {
                        case "NBG1?!": return ascii(compatible ? "NBG1OK" : "NBG1NO");
                        case "NBG1ST": return ascii(++polls == 1 ? "NBG1WT" : "NBG1OK");
                        case "NBG1ON":
                            activated = valid;
                            return ascii(valid ? "NBG1OK" : "NBG1NO");
                        case "NBG1AB":
                            aborted = true;
                            return ascii("NBG1OK");
                        default: throw new AssertionError("control command");
                    }
                case 0x76:
                    check(polls == 2 && index == 5 && responseLength == 11 && data.length == 27,
                            "stock begin envelope");
                    check(le(data, 0, 4) == 22184 && data[4] == 1 && data[9] == 1 && data[10] == 0
                            && Arrays.equals(Arrays.copyOfRange(data, 5, 9), ascii("NBG1")), "stock begin fields");
                    beginDigest = Arrays.copyOfRange(data, 11, 27);
                    return new byte[]{1, 4, 0, -1, -1, -1, -1, 0, 0, 0, 0};
                case 0x77:
                    check(index == sequence % 4 && data.length == (sequence == 173 ? 40 : 128), "chunk size/order");
                    check(responseLength == (index == 3 || sequence == 173 ? 4 : -1), "chunk ACK cadence");
                    uploaded.write(data, 0, data.length);
                    int ack = sequence++;
                    return responseLength < 0 ? null : new byte[]{(byte) (losePacket ? ack + 1 : ack), 0, 0, 0};
                case 0x78:
                    check(index == 0 && data.length == 0 && responseLength == 0 && sequence == 174,
                            "stock finish envelope");
                    finished = true;
                    return new byte[0];
                default: throw new AssertionError("command");
            }
        }
    }
}

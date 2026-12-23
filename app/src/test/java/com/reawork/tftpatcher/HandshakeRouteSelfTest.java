package com.reawork.tftpatcher;

import java.util.Arrays;

public final class HandshakeRouteSelfTest {
    public static void main(String[] args) {
        check(HandshakeRoute.offerChoice("N9DF0000000000"));
        check(!HandshakeRoute.offerChoice("N9DQ0000000000"));
        check(!HandshakeRoute.offerChoice("N9DF"));
        check(!HandshakeRoute.offerChoice(null));
        for (HandshakeRoute route : HandshakeRoute.values()) {
            int peer = route == HandshakeRoute.STANDARD ? 4 : 9;
            for (int cmd : new int[]{0x5B, 0x5C, 0x5D}) {
                int len = cmd == 0x5B ? 0 : cmd == 0x5C ? 32 : 14;
                byte[] data = new byte[len];
                Arrays.fill(data, (byte) 7);
                byte[] request = route.request(cmd, data);
                byte[] header = {0x5A, (byte) 0xA5, (byte) len, 0x3E, (byte) peer, (byte) cmd, 0};
                check(Arrays.equals(header, Arrays.copyOf(request, 7)));
                check(Arrays.equals(data, Arrays.copyOfRange(request, 7, request.length)));
                byte[] response = new byte[cmd == 0x5B ? 37 : 7];
                response[3] = (byte) peer;
                response[4] = 0x3E;
                response[5] = (byte) cmd;
                check(route.matches(response, cmd));
                check(!route.matches(response, cmd + 1));
                check(!route.matches(Arrays.copyOf(response, response.length - 1), cmd));
                response[3] = (byte) (peer == 4 ? 9 : 4);
                check(!route.matches(response, cmd));
                response[3] = (byte) peer;
                response[4] = 0;
                if (peer == 9) check(!route.matches(response, cmd));
            }
        }
        System.out.println("HandshakeRouteSelfTest PASS");
    }

    private static void check(boolean condition) {
        if (!condition) throw new AssertionError();
    }
}

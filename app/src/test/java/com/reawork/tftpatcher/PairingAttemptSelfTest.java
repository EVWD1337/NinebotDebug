package com.reawork.tftpatcher;

import java.util.Arrays;
import java.util.concurrent.CompletableFuture;

public final class PairingAttemptSelfTest {
    public static void main(String[] args) {
        byte[] input = new byte[32];
        Arrays.fill(input, (byte) 7);
        PairingAttempt attempt = new PairingAttempt(input.clone());
        CompletableFuture<Void> auth = new CompletableFuture<>();
        auth.whenComplete(attempt::finishAuthentication);
        check(!attempt.result.isDone() && Arrays.equals(input, attempt.secret));
        auth.complete(null);
        check(Arrays.equals(attempt.result.join(), Arrays.copyOf(input, 16)));
        check(Arrays.equals(attempt.secret, new byte[32]));

        PairingAttempt rejected = new PairingAttempt(input.clone());
        rejected.finishAuthentication(null, new IllegalStateException("denied"));
        check(rejected.result.isCompletedExceptionally());
        check(Arrays.equals(rejected.secret, new byte[32]));

        PairingAttempt disconnected = new PairingAttempt(input.clone());
        disconnected.result.completeExceptionally(new IllegalStateException("disconnected"));
        disconnected.finishAuthentication(null, null);
        check(disconnected.result.isCompletedExceptionally());
        check(Arrays.equals(disconnected.secret, new byte[32]));
        System.out.println("PairingAttemptSelfTest PASS");
    }

    private static void check(boolean condition) {
        if (!condition) throw new AssertionError();
    }
}

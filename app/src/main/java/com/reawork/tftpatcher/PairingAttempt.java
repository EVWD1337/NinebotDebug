package com.reawork.tftpatcher;

import java.util.Arrays;
import java.util.concurrent.CompletableFuture;

/** Keep the candidate alive until the asynchronous AUTH response resolves this attempt. */
final class PairingAttempt {
    final byte[] secret;
    final CompletableFuture<byte[]> result = new CompletableFuture<>();

    PairingAttempt(byte[] secret) {
        this.secret = secret;
        result.whenComplete((key, error) -> Arrays.fill(secret, (byte) 0));
    }

    void finishAuthentication(Void unused, Throwable error) {
        if (error != null) {
            result.completeExceptionally(error);
        } else {
            byte[] key = Arrays.copyOf(secret, 16);
            if (!result.complete(key)) Arrays.fill(key, (byte) 0);
        }
    }
}

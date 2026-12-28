/*
 * Copyright 2026 HiveMQ DB RBAC contributors
 * Portions derived from HiveMQ File RBAC Extension, Copyright 2019-present HiveMQ GmbH
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * Modified by HiveMQ DB RBAC contributors in 2026: reimplemented PKCS#5 PBKDF2
 * with HMAC-SHA512 on top of the JDK so the hash format stays compatible with
 * the original extension without bundling an external crypto provider.
 */

package org.hivemqrbac.security;

import org.jetbrains.annotations.NotNull;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.security.GeneralSecurityException;
import java.util.Arrays;

public final class Hashing {

    private static final @NotNull String HMAC_ALGORITHM = "HmacSHA512";
    private static final int HASH_LENGTH_BYTES = 64;

    private Hashing() {
    }

    /**
     * Derives a 512-bit key using PBKDF2-HMAC-SHA512, compatible with the
     * original HiveMQ File RBAC Extension password hash format.
     */
    public static byte @NotNull [] createHash(
            final byte @NotNull [] password,
            final byte @NotNull [] salt,
            final int iterations) {
        if (iterations < 1) {
            throw new IllegalArgumentException("Iterations must be larger than 0");
        }
        try {
            final var mac = Mac.getInstance(HMAC_ALGORITHM);
            // HMAC pads keys shorter than the block size with zero bytes, so a single zero byte
            // produces the same result as an empty password key.
            final var key = password.length == 0 ? new byte[]{0} : password;
            mac.init(new SecretKeySpec(key, HMAC_ALGORITHM));

            mac.update(salt);
            mac.update(new byte[]{0, 0, 0, 1});
            var u = mac.doFinal();
            final var result = Arrays.copyOf(u, HASH_LENGTH_BYTES);
            for (var iteration = 1; iteration < iterations; iteration++) {
                u = mac.doFinal(u);
                for (var i = 0; i < result.length; i++) {
                    result[i] ^= u[i];
                }
            }
            return result;
        } catch (final GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA512 is not available", e);
        }
    }
}

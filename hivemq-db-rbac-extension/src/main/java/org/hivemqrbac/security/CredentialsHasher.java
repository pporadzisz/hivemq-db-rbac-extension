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
 * Modified by HiveMQ DB RBAC contributors in 2026: replaced Caffeine and
 * BouncyCastle-based verification with a small bounded JDK-only cache and
 * constant-time comparisons, while keeping the salt:iterations:hash format.
 */

package org.hivemqrbac.security;

import org.jetbrains.annotations.NotNull;

import java.security.MessageDigest;
import java.util.Base64;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

public final class CredentialsHasher {

    private static final long CACHE_TTL_NANOS = TimeUnit.SECONDS.toNanos(30);
    private static final int MAX_CACHE_ENTRIES = 1000;
    private static final int MAX_ITERATIONS = 10_000_000;

    private final ConcurrentHashMap<String, CacheEntry> hashCache = new ConcurrentHashMap<>();

    public boolean checkCredentials(final @NotNull String base64Password, final @NotNull String storedPassword) {
        final var parts = storedPassword.split(":", -1);
        if (parts.length != 3 || parts[0].isEmpty() || parts[1].isEmpty() || parts[2].isEmpty()) {
            return false;
        }
        final int iterations;
        final byte[] salt;
        final byte[] expectedHash;
        try {
            iterations = Integer.parseInt(parts[1]);
            if (iterations < 1 || iterations > MAX_ITERATIONS) {
                return false;
            }
            salt = Base64.getDecoder().decode(parts[0]);
            expectedHash = Base64.getDecoder().decode(parts[2]);
        } catch (final IllegalArgumentException e) {
            return false;
        }
        if (expectedHash.length != 64) {
            return false;
        }

        final var passwordBytes = Base64.getDecoder().decode(base64Password);
        final var cacheKey = base64Password + ":" + parts[0] + ":" + iterations;
        final var now = System.nanoTime();
        var computedHash = cachedHash(cacheKey, now);
        if (computedHash == null) {
            computedHash = Hashing.createHash(passwordBytes, salt, iterations);
            if (hashCache.size() >= MAX_CACHE_ENTRIES) {
                hashCache.clear();
            }
            hashCache.put(cacheKey, new CacheEntry(computedHash, now + CACHE_TTL_NANOS));
        }
        return MessageDigest.isEqual(computedHash, expectedHash);
    }

    private byte @org.jetbrains.annotations.Nullable [] cachedHash(final @NotNull String key, final long now) {
        final var entry = hashCache.get(key);
        if (entry == null) {
            return null;
        }
        if (entry.expiresAtNanos <= now) {
            hashCache.remove(key, entry);
            return null;
        }
        return entry.hash;
    }

    private static final class CacheEntry {

        private final byte @NotNull [] hash;
        private final long expiresAtNanos;

        private CacheEntry(final byte @NotNull [] hash, final long expiresAtNanos) {
            this.hash = hash;
            this.expiresAtNanos = expiresAtNanos;
        }
    }
}

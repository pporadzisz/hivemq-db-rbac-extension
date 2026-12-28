/*
 * Copyright 2026 HiveMQ DB RBAC contributors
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
 */

package org.hivemqrbac;

import org.hivemqrbac.security.CredentialsHasher;
import org.hivemqrbac.security.Hashing;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HashingTest {

    // Vector from the original HiveMQ File RBAC Extension example credentials for password "pass1".
    private static final String SALT = "XSPQPtRLc3N1kHRGPP4hn92JW7emp8n9";
    private static final String HASH = "FY12nwpUEbBK9EKQ/Aw/rQKSoA7jXsC0HKELwU2mLCVU39bJVK0zf4NemuFeDOHPO4BW1nOjxi6NporkC6rUog==";
    private static final String STORED = "WFNQUVB0UkxjM04xa0hSR1BQNGhuOTJKVzdlbXA4bjk=:100:" + HASH;

    @Test
    void matchesOriginalHiveMqHashVector() {
        final var password = "pass1".getBytes(StandardCharsets.UTF_8);
        final var salt = SALT.getBytes(StandardCharsets.UTF_8);
        final var result = Hashing.createHash(password, salt, 100);
        assertEquals(HASH, Base64.getEncoder().encodeToString(result));
    }

    @Test
    void credentialsHasherAcceptsOriginalStoredPassword() {
        final var hasher = new CredentialsHasher();
        final var base64Password = Base64.getEncoder().encodeToString("pass1".getBytes(StandardCharsets.UTF_8));
        assertTrue(hasher.checkCredentials(base64Password, STORED));
        final var wrongPassword = Base64.getEncoder().encodeToString("wrong".getBytes(StandardCharsets.UTF_8));
        assertFalse(hasher.checkCredentials(wrongPassword, STORED));
    }

    @Test
    void credentialsHasherRejectsMalformedValues() {
        final var hasher = new CredentialsHasher();
        final var base64Password = Base64.getEncoder().encodeToString("pass1".getBytes(StandardCharsets.UTF_8));
        assertFalse(hasher.checkCredentials(base64Password, "not-a-hash"));
        assertFalse(hasher.checkCredentials(base64Password, "!!!:100:" + HASH));
        assertFalse(hasher.checkCredentials(base64Password, "WFNQUVB0UkxjM04xa0hSR1BQNGhuOTJKVzdlbXA4bjk=:0:" + HASH));
        assertFalse(hasher.checkCredentials(base64Password, "WFNQUVB0UkxjM04xa0hSR1BQNGhuOTJKVzdlbXA4bjk=:abc:" + HASH));
        assertFalse(hasher.checkCredentials(base64Password, "WFNQUVB0UkxjM04xa0hSR1BQNGhuOTJKVzdlbXA4bjk=:100:AAAA"));
    }

    @Test
    void supportsEmptyPasswordAndRejectsInvalidIterations() {
        final var hash = Hashing.createHash(new byte[0], new byte[]{1, 2, 3}, 1);
        assertEquals(64, hash.length);
        assertThrows(IllegalArgumentException.class, () -> Hashing.createHash(new byte[]{1}, new byte[]{2}, 0));
    }
}

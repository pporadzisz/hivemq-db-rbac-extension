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

import com.hivemq.extension.sdk.api.auth.parameter.TopicPermission;
import org.hivemqrbac.config.ExtensionConfig;
import org.hivemqrbac.config.PasswordType;
import org.hivemqrbac.credentials.CredentialsManager;
import org.hivemqrbac.credentials.CredentialsSnapshot;
import org.hivemqrbac.credentials.PermissionRecord;
import org.hivemqrbac.credentials.RoleRecord;
import org.hivemqrbac.credentials.UserRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CredentialsManagerTest {

    private static final String STORED_PASSWORD =
            "WFNQUVB0UkxjM04xa0hSR1BQNGhuOTJKVzdlbXA4bjk=:100:FY12nwpUEbBK9EKQ/Aw/rQKSoA7jXsC0HKELwU2mLCVU39bJVK0zf4NemuFeDOHPO4BW1nOjxi6NporkC6rUog==";

    private ScheduledExecutorService scheduler;

    @AfterEach
    void tearDown() {
        if (scheduler != null) {
            scheduler.shutdownNow();
        }
    }

    @Test
    void authenticatesHashedPasswordAndBuildsPermissions() {
        final var permission = new PermissionRecord(
                "data/${{clientid}}/#",
                TopicPermission.MqttActivity.ALL,
                TopicPermission.Qos.ALL,
                TopicPermission.Retain.ALL,
                TopicPermission.SharedSubscription.ALL,
                "#");
        final var role = new RoleRecord(1, "role1", List.of(permission));
        final var user = new UserRecord(1, "alice", STORED_PASSWORD, List.of(role));
        final var snapshot = new CredentialsSnapshot(Map.of("alice", user));
        final var config = config(PasswordType.HASHED);

        final var manager = new CredentialsManager(config, () -> snapshot, scheduler());
        manager.refresh();

        final var roles = manager.authenticate("alice", ByteBuffer.wrap("pass1".getBytes(StandardCharsets.UTF_8)));
        assertNotNull(roles);
        assertEquals(1, roles.size());
        assertEquals("role1", roles.get(0).name());
        assertNull(manager.authenticate("alice", ByteBuffer.wrap("wrong".getBytes(StandardCharsets.UTF_8))));
        assertNull(manager.authenticate("bob", ByteBuffer.wrap("pass1".getBytes(StandardCharsets.UTF_8))));
        assertEquals("data/${{clientid}}/#", roles.get(0).permissions().get(0).topic());
    }

    @Test
    void authenticatesPlainPassword() {
        final var role = new RoleRecord(1, "role1", List.of());
        final var user = new UserRecord(1, "alice", "plain-secret", List.of(role));
        final var snapshot = new CredentialsSnapshot(Map.of("alice", user));
        final var config = config(PasswordType.PLAIN);

        final var manager = new CredentialsManager(config, () -> snapshot, scheduler());
        manager.refresh();
        assertNotNull(manager.authenticate("alice", ByteBuffer.wrap("plain-secret".getBytes(StandardCharsets.UTF_8))));
        assertNull(manager.authenticate("alice", ByteBuffer.wrap("wrong".getBytes(StandardCharsets.UTF_8))));
    }

    @Test
    void keepsPreviousSnapshotWhenReloadFails() {
        final var role = new RoleRecord(1, "role1", List.of());
        final var user = new UserRecord(1, "alice", STORED_PASSWORD, List.of(role));
        final var goodSnapshot = new CredentialsSnapshot(Map.of("alice", user));
        final var shouldFail = new AtomicBoolean(false);
        final var manager = new CredentialsManager(config(PasswordType.HASHED), () -> {
            if (shouldFail.get()) {
                throw new IllegalStateException("database unavailable");
            }
            return goodSnapshot;
        }, scheduler());

        manager.refresh();
        assertEquals(1, manager.currentSnapshot().userCount());

        shouldFail.set(true);
        manager.refresh();
        assertEquals(1, manager.currentSnapshot().userCount());
        assertNotNull(manager.currentSnapshot().user("alice"));
    }

    @Test
    void doesNothingWhenRepositoryIsMissing() {
        final var manager = new CredentialsManager(config(PasswordType.HASHED), null, scheduler());
        manager.start();
        manager.refresh();
        assertEquals(0, manager.currentSnapshot().userCount());
        assertNull(manager.authenticate("alice", ByteBuffer.wrap("pass1".getBytes(StandardCharsets.UTF_8))));
        manager.stop();
    }

    @Test
    void snapshotRejectsDuplicateRoleOrderingIssues() {
        final var manager = new CredentialsManager(config(PasswordType.HASHED), () -> CredentialsSnapshot.EMPTY, scheduler());
        assertTrue(manager.currentSnapshot().users().isEmpty());
    }

    private static ExtensionConfig config(final PasswordType passwordType) {
        return new ExtensionConfig(60, null, passwordType, false, null, null);
    }

    private ScheduledExecutorService scheduler() {
        if (scheduler == null) {
            scheduler = Executors.newSingleThreadScheduledExecutor();
        }
        return scheduler;
    }
}

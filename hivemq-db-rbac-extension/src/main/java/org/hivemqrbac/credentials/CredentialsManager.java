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
 * Modified by HiveMQ DB RBAC contributors in 2026: replaced file reloading with
 * periodic PostgreSQL snapshot loading and credential/permission validation.
 */

package org.hivemqrbac.credentials;

import com.hivemq.extension.sdk.api.auth.parameter.TopicPermission;
import com.hivemq.extension.sdk.api.services.builder.Builders;
import org.hivemqrbac.ExtensionConstants;
import org.hivemqrbac.config.ExtensionConfig;
import org.hivemqrbac.config.PasswordType;
import org.hivemqrbac.security.CredentialsHasher;
import org.hivemqrbac.security.Substitution;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public final class CredentialsManager {

    private static final @NotNull Logger LOG = LoggerFactory.getLogger(CredentialsManager.class);

    private final @NotNull ExtensionConfig extensionConfig;
    private final @Nullable CredentialsRepository repository;
    private final @NotNull ScheduledExecutorService scheduler;
    private final @NotNull CredentialsHasher credentialsHasher = new CredentialsHasher();
    private final AtomicReference<CredentialsSnapshot> snapshot = new AtomicReference<>(CredentialsSnapshot.EMPTY);
    private volatile @Nullable ScheduledFuture<?> refreshFuture;
    private volatile boolean stopped;

    public CredentialsManager(
            final @NotNull ExtensionConfig extensionConfig,
            final @Nullable CredentialsRepository repository,
            final @NotNull ScheduledExecutorService scheduler) {
        this.extensionConfig = extensionConfig;
        this.repository = repository;
        this.scheduler = scheduler;
    }

    public void start() {
        if (repository == null) {
            LOG.error("{}: DB RBAC is disabled because the configuration is invalid: {}",
                    ExtensionConstants.EXTENSION_NAME, extensionConfig.configurationError());
            return;
        }
        refresh();
        final var interval = extensionConfig.reloadIntervalSeconds();
        refreshFuture = scheduler.scheduleWithFixedDelay(
                this::refresh,
                interval,
                interval,
                TimeUnit.SECONDS);
    }

    public void stop() {
        stopped = true;
        final var future = refreshFuture;
        if (future != null) {
            future.cancel(true);
        }
    }

    public void refresh() {
        if (stopped || repository == null) {
            return;
        }
        try {
            final var newSnapshot = repository.load();
            snapshot.set(newSnapshot);
            LOG.info("Loaded DB RBAC snapshot: {} active user(s)", newSnapshot.userCount());
        } catch (final Exception e) {
            LOG.warn("Could not reload DB RBAC snapshot, keeping previous snapshot: {}", e.getMessage());
            LOG.debug("DB RBAC reload failure", e);
        }
    }

    public @Nullable List<RoleRecord> authenticate(final @NotNull String username, final @NotNull ByteBuffer password) {
        final var user = snapshot.get().user(username);
        if (user == null || user.password().isEmpty()) {
            return null;
        }
        final var passwordBytes = readBytes(password);
        final boolean matches;
        if (extensionConfig.passwordType() == PasswordType.HASHED) {
            final var base64Password = Base64.getEncoder().encodeToString(passwordBytes);
            matches = credentialsHasher.checkCredentials(base64Password, user.password());
        } else {
            final var stored = user.password().getBytes(StandardCharsets.UTF_8);
            matches = MessageDigest.isEqual(passwordBytes, stored);
        }
        return matches ? user.roles() : null;
    }

    public @NotNull List<TopicPermission> getPermissions(
            final @NotNull String clientId,
            final @NotNull String username,
            final @NotNull List<RoleRecord> roles) {
        final var topicPermissions = new ArrayList<TopicPermission>();
        for (final var role : roles) {
            for (final var permission : role.permissions()) {
                topicPermissions.add(Builders.topicPermission()
                        .topicFilter(Substitution.substitute(permission.topic(), clientId, username))
                        .activity(permission.activity())
                        .type(TopicPermission.PermissionType.ALLOW)
                        .retain(permission.retain())
                        .qos(permission.qos())
                        .sharedSubscription(permission.sharedSubscription())
                        .sharedGroup(permission.sharedGroup())
                        .build());
            }
        }
        return topicPermissions;
    }

    public @NotNull CredentialsSnapshot currentSnapshot() {
        return snapshot.get();
    }

    private static byte @NotNull [] readBytes(final @NotNull ByteBuffer buffer) {
        final var duplicate = buffer.duplicate();
        final var bytes = new byte[duplicate.remaining()];
        duplicate.get(bytes);
        return bytes;
    }
}

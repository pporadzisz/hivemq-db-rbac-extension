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
 * Modified by HiveMQ DB RBAC contributors in 2026: added PostgreSQL database
 * configuration and made the snapshot extraction reload interval explicit.
 */

package org.hivemqrbac.config;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

public final class ExtensionConfig {

    private final int reloadIntervalSeconds;
    private final @Nullable Set<String> listenerNames;
    private final @NotNull PasswordType passwordType;
    private final boolean nextExtensionInsteadOfFail;
    private final @Nullable DatabaseConfig database;
    private final @Nullable String configurationError;

    public ExtensionConfig(
            final int reloadIntervalSeconds,
            final @Nullable Set<String> listenerNames,
            final @NotNull PasswordType passwordType,
            final boolean nextExtensionInsteadOfFail,
            final @Nullable DatabaseConfig database,
            final @Nullable String configurationError) {
        this.reloadIntervalSeconds = reloadIntervalSeconds;
        this.listenerNames = listenerNames == null ? null :
                Collections.unmodifiableSet(new LinkedHashSet<>(listenerNames));
        this.passwordType = passwordType;
        this.nextExtensionInsteadOfFail = nextExtensionInsteadOfFail;
        this.database = database;
        this.configurationError = configurationError;
    }

    public static @NotNull ExtensionConfig failClosed(final @NotNull String error) {
        return new ExtensionConfig(60, null, PasswordType.HASHED, false, null, error);
    }

    public int reloadIntervalSeconds() {
        return reloadIntervalSeconds;
    }

    public @Nullable Set<String> listenerNames() {
        return listenerNames;
    }

    public @NotNull PasswordType passwordType() {
        return passwordType;
    }

    public boolean nextExtensionInsteadOfFail() {
        return nextExtensionInsteadOfFail;
    }

    public @Nullable DatabaseConfig database() {
        return database;
    }

    public @Nullable String configurationError() {
        return configurationError;
    }

    @Override
    public @NotNull String toString() {
        return "ExtensionConfig{" + "reloadIntervalSeconds=" + reloadIntervalSeconds + ", listenerNames=" +
                listenerNames + ", passwordType=" + passwordType + ", nextExtensionInsteadOfFail=" +
                nextExtensionInsteadOfFail + ", database=" + database + ", configurationError='" +
                configurationError + '\'' + '}';
    }
}

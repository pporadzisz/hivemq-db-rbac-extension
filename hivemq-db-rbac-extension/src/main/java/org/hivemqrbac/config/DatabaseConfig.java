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

package org.hivemqrbac.config;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

public final class DatabaseConfig {

    private final @NotNull String host;
    private final int port;
    private final @NotNull String name;
    private final @NotNull String user;
    private final @NotNull String password;
    private final @Nullable String schema;
    private final @NotNull String sslMode;
    private final int connectionTimeoutSeconds;
    private final int socketTimeoutSeconds;

    public DatabaseConfig(
            final @NotNull String host,
            final int port,
            final @NotNull String name,
            final @NotNull String user,
            final @NotNull String password,
            final @Nullable String schema,
            final @NotNull String sslMode,
            final int connectionTimeoutSeconds,
            final int socketTimeoutSeconds) {
        this.host = host;
        this.port = port;
        this.name = name;
        this.user = user;
        this.password = password;
        this.schema = schema == null || schema.isBlank() ? null : schema;
        this.sslMode = sslMode;
        this.connectionTimeoutSeconds = connectionTimeoutSeconds;
        this.socketTimeoutSeconds = socketTimeoutSeconds;
    }

    public @NotNull String jdbcUrl() {
        final var url = new StringBuilder("jdbc:postgresql://")
                .append(host)
                .append(':')
                .append(port)
                .append('/')
                .append(encode(name));
        var firstParameter = true;
        firstParameter = appendParameter(url, firstParameter, "ApplicationName", "hivemq-db-rbac");
        firstParameter = appendParameter(url, firstParameter, "connectTimeout",
                Integer.toString(connectionTimeoutSeconds));
        firstParameter = appendParameter(url, firstParameter, "socketTimeout", Integer.toString(socketTimeoutSeconds));
        firstParameter = appendParameter(url, firstParameter, "sslmode", sslMode);
        if (schema != null) {
            appendParameter(url, firstParameter, "currentSchema", schema);
        }
        return url.toString();
    }

    private static boolean appendParameter(
            final @NotNull StringBuilder url,
            final boolean first,
            final @NotNull String key,
            final @NotNull String value) {
        url.append(first ? '?' : '&').append(key).append('=').append(encode(value));
        return false;
    }

    private static @NotNull String encode(final @NotNull String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    public @NotNull Properties connectionProperties() {
        final var properties = new Properties();
        properties.setProperty("user", user);
        properties.setProperty("password", password);
        return properties;
    }

    public @NotNull String host() {
        return host;
    }

    public int port() {
        return port;
    }

    public @NotNull String name() {
        return name;
    }

    public @NotNull String user() {
        return user;
    }

    public @NotNull String sslMode() {
        return sslMode;
    }

    public @Nullable String schema() {
        return schema;
    }

    @Override
    public @NotNull String toString() {
        return "DatabaseConfig{" + "host='" + host + '\'' + ", port=" + port + ", name='" + name + '\'' +
                ", user='" + user + '\'' + ", schema='" + schema + '\'' + ", sslMode='" + sslMode + '\'' +
                ", connectionTimeoutSeconds=" + connectionTimeoutSeconds + ", socketTimeoutSeconds=" +
                socketTimeoutSeconds + '}';
    }
}

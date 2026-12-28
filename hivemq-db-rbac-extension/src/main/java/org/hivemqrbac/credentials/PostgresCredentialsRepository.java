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

package org.hivemqrbac.credentials;

import com.hivemq.extension.sdk.api.auth.parameter.TopicPermission;
import org.hivemqrbac.config.DatabaseConfig;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Loads a consistent snapshot of all active users, roles, permissions and role
 * assignments from the tables created by the django-hivemq-rbac package.
 */
public final class PostgresCredentialsRepository implements CredentialsRepository {

    private static final @NotNull Logger LOG = LoggerFactory.getLogger(PostgresCredentialsRepository.class);

    private static final @NotNull String USERS_SQL =
            "SELECT id, username, password FROM hivemq_rbac_user WHERE is_active = TRUE ORDER BY id";
    private static final @NotNull String ROLES_PERMISSIONS_SQL =
            "SELECT r.id AS role_id, r.name AS role_name, " +
                    "p.id AS permission_id, p.topic, p.activity, p.qos, p.retain, " +
                    "p.shared_subscription, p.shared_group " +
                    "FROM hivemq_rbac_role r " +
                    "LEFT JOIN hivemq_rbac_permission p ON p.role_id = r.id " +
                    "ORDER BY r.id, p.position, p.id";
    private static final @NotNull String USER_ROLES_SQL =
            "SELECT user_id, role_id FROM hivemq_rbac_user_role ORDER BY id";

    private final @NotNull DatabaseConfig databaseConfig;

    public PostgresCredentialsRepository(final @NotNull DatabaseConfig databaseConfig) {
        this.databaseConfig = databaseConfig;
        try {
            Class.forName("org.postgresql.Driver");
        } catch (final ClassNotFoundException e) {
            throw new IllegalStateException("PostgreSQL JDBC driver is not available", e);
        }
    }

    @Override
    public @NotNull CredentialsSnapshot load() throws SQLException {
        try (final Connection connection = DriverManager.getConnection(
                databaseConfig.jdbcUrl(),
                databaseConfig.connectionProperties())) {
            connection.setAutoCommit(false);
            connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            try {
                final var rolesById = loadRoles(connection);
                final var roleIdsByUser = loadUserRoleIds(connection);
                final var users = loadUsers(connection, rolesById, roleIdsByUser);
                connection.commit();
                return new CredentialsSnapshot(users);
            } catch (final Exception e) {
                try {
                    connection.rollback();
                } catch (final SQLException rollbackException) {
                    LOG.debug("Rollback of RBAC snapshot query failed", rollbackException);
                }
                if (e instanceof SQLException) {
                    throw (SQLException) e;
                }
                throw new SQLException("Could not load RBAC snapshot", e);
            }
        }
    }

    private static @NotNull Map<Long, RoleRecord> loadRoles(final @NotNull Connection connection)
            throws SQLException {
        final Map<Long, String> roleNames = new LinkedHashMap<>();
        final Map<Long, List<PermissionRecord>> rolePermissions = new HashMap<>();
        try (final var statement = connection.createStatement();
                final ResultSet resultSet = statement.executeQuery(ROLES_PERMISSIONS_SQL)) {
            while (resultSet.next()) {
                final var roleId = resultSet.getLong("role_id");
                roleNames.putIfAbsent(roleId, resultSet.getString("role_name"));
                final var permissions = rolePermissions.computeIfAbsent(roleId, ignored -> new ArrayList<>());
                final var permissionId = resultSet.getLong("permission_id");
                if (resultSet.wasNull()) {
                    continue;
                }
                final var permission = toPermission(roleId, permissionId, resultSet);
                if (permission != null) {
                    permissions.add(permission);
                }
            }
        }
        final Map<Long, RoleRecord> rolesById = new LinkedHashMap<>();
        for (final var entry : roleNames.entrySet()) {
            rolesById.put(entry.getKey(), new RoleRecord(
                    entry.getKey(),
                    entry.getValue(),
                    rolePermissions.getOrDefault(entry.getKey(), List.of())));
        }
        return rolesById;
    }

    private static @Nullable PermissionRecord toPermission(
            final long roleId,
            final long permissionId,
            final @NotNull ResultSet resultSet) throws SQLException {
        final var topic = resultSet.getString("topic");
        if (topic == null || topic.isEmpty()) {
            LOG.warn("Ignoring permission {} of role {} because its topic is empty", permissionId, roleId);
            return null;
        }
        try {
            final var activity = parseEnum(
                    TopicPermission.MqttActivity.class, resultSet.getString("activity"),
                    TopicPermission.MqttActivity.ALL);
            final var qos = parseEnum(TopicPermission.Qos.class, resultSet.getString("qos"), TopicPermission.Qos.ALL);
            final var retain = parseEnum(
                    TopicPermission.Retain.class, resultSet.getString("retain"), TopicPermission.Retain.ALL);
            final var sharedSubscription = parseEnum(
                    TopicPermission.SharedSubscription.class,
                    resultSet.getString("shared_subscription"),
                    TopicPermission.SharedSubscription.ALL);
            var sharedGroup = resultSet.getString("shared_group");
            if (sharedGroup == null || sharedGroup.isEmpty()) {
                sharedGroup = "#";
            }
            return new PermissionRecord(topic, activity, qos, retain, sharedSubscription, sharedGroup);
        } catch (final IllegalArgumentException e) {
            LOG.warn("Ignoring permission {} of role {} because it contains an unsupported value: {}",
                    permissionId, roleId, e.getMessage());
            return null;
        }
    }

    private static <E extends Enum<E>> @NotNull E parseEnum(
            final @NotNull Class<E> enumType,
            final @Nullable String value,
            final @NotNull E defaultValue) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        return Enum.valueOf(enumType, value.trim().toUpperCase(Locale.ROOT));
    }

    private static @NotNull Map<Long, List<Long>> loadUserRoleIds(final @NotNull Connection connection)
            throws SQLException {
        final Map<Long, List<Long>> roleIdsByUser = new HashMap<>();
        try (final var statement = connection.createStatement();
                final ResultSet resultSet = statement.executeQuery(USER_ROLES_SQL)) {
            while (resultSet.next()) {
                roleIdsByUser.computeIfAbsent(resultSet.getLong("user_id"), ignored -> new ArrayList<>())
                        .add(resultSet.getLong("role_id"));
            }
        }
        return roleIdsByUser;
    }

    private static @NotNull Map<String, UserRecord> loadUsers(
            final @NotNull Connection connection,
            final @NotNull Map<Long, RoleRecord> rolesById,
            final @NotNull Map<Long, List<Long>> roleIdsByUser) throws SQLException {
        final Map<String, UserRecord> users = new LinkedHashMap<>();
        try (final var statement = connection.createStatement();
                final ResultSet resultSet = statement.executeQuery(USERS_SQL)) {
            while (resultSet.next()) {
                final var userId = resultSet.getLong("id");
                final var username = resultSet.getString("username");
                final var password = resultSet.getString("password");
                if (username == null || password == null) {
                    LOG.warn("Ignoring user {} because username or password is NULL", userId);
                    continue;
                }
                final List<RoleRecord> roles = new ArrayList<>();
                for (final var roleId : roleIdsByUser.getOrDefault(userId, List.of())) {
                    final var role = rolesById.get(roleId);
                    if (role != null) {
                        roles.add(role);
                    }
                }
                users.put(username, new UserRecord(userId, username, password, roles));
            }
        }
        return users;
    }
}

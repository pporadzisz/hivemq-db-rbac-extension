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
import org.hivemqrbac.config.DatabaseConfig;
import org.hivemqrbac.config.ExtensionConfig;
import org.hivemqrbac.config.PasswordType;
import org.hivemqrbac.credentials.CredentialsManager;
import org.hivemqrbac.credentials.PostgresCredentialsRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@EnabledIfEnvironmentVariable(named = "HIVEMQ_RBAC_PG_TEST", matches = "1")
class PostgresCredentialsRepositoryIntegrationTest {

    private static final String STORED_PASS1 =
            "WFNQUVB0UkxjM04xa0hSR1BQNGhuOTJKVzdlbXA4bjk=:100:FY12nwpUEbBK9EKQ/Aw/rQKSoA7jXsC0HKELwU2mLCVU39bJVK0zf4NemuFeDOHPO4BW1nOjxi6NporkC6rUog==";
    private static final String STORED_ADMIN =
            "Vjc1a0lxQ3Nvb0ljNFVHNE9WRnM3RG1IZmdNUFcwVGY=:100:PL2FLqfpdhONG7qXjAMmdVn4wlMiXnypdXiFW09zqorFhKgoiixFQw2EVJJfE9Zn79q45V7Xpc6JeKLp0ntmYA==";

    @Test
    void loadsSnapshotFromPostgresSchemaAndAuthenticates() throws Exception {
        final var host = env("HIVEMQ_RBAC_PG_HOST", "127.0.0.1");
        final var port = Integer.parseInt(env("HIVEMQ_RBAC_PG_PORT", "5432"));
        final var dbName = env("HIVEMQ_RBAC_PG_DB", "hivemq_rbac_test");
        final var user = env("HIVEMQ_RBAC_PG_USER", "postgres");
        final var password = env("HIVEMQ_RBAC_PG_PASSWORD", "postgres");
        final var schema = "hivemq_rbac_it_" + Long.toUnsignedString(System.nanoTime(), 36);

        final var baseConfig = new DatabaseConfig(host, port, dbName, user, password, null, "disable", 5, 10);
        final var databaseConfig = new DatabaseConfig(host, port, dbName, user, password, schema, "disable", 5, 10);
        final var scheduler = Executors.newSingleThreadScheduledExecutor();
        try (final Connection admin = DriverManager.getConnection(baseConfig.jdbcUrl(), baseConfig.connectionProperties())) {
            admin.createStatement().execute("CREATE SCHEMA " + schema);
            try {
                seedSchema(admin, schema);
                final var repository = new PostgresCredentialsRepository(databaseConfig);
                final var snapshot = repository.load();

                assertEquals(2, snapshot.userCount());
                assertNull(snapshot.user("blocked"));
                final var user1 = snapshot.user("user1");
                assertNotNull(user1);
                assertEquals(2, user1.roles().size());
                assertEquals("role1", user1.roles().get(0).name());
                assertEquals(3, user1.roles().get(0).permissions().size());
                assertEquals("data/${{clientid}}/#", user1.roles().get(0).permissions().get(0).topic());
                assertEquals("outgoing/${{clientid}}", user1.roles().get(0).permissions().get(1).topic());
                assertEquals(TopicPermission.MqttActivity.PUBLISH,
                        user1.roles().get(0).permissions().get(1).activity());
                assertEquals(TopicPermission.Retain.RETAINED,
                        user1.roles().get(0).permissions().get(1).retain());
                assertEquals("incoming/${{username}}/actions", user1.roles().get(0).permissions().get(2).topic());
                assertEquals(0, user1.roles().get(1).permissions().size());

                final var adminUser = snapshot.user("admin-user");
                assertNotNull(adminUser);
                assertEquals(1, adminUser.roles().size());
                assertEquals("#", adminUser.roles().get(0).permissions().get(0).topic());

                final var config = new ExtensionConfig(60, null, PasswordType.HASHED, false, databaseConfig, null);
                final var manager = new CredentialsManager(config, repository, scheduler);
                manager.refresh();
                final var roles = manager.authenticate(
                        "user1",
                        ByteBuffer.wrap("pass1".getBytes(StandardCharsets.UTF_8)));
                assertNotNull(roles);
                assertEquals(2, roles.size());
                assertTrue(manager.authenticate(
                        "user1",
                        ByteBuffer.wrap("wrong".getBytes(StandardCharsets.UTF_8))) == null);
                assertNotNull(manager.authenticate(
                        "admin-user",
                        ByteBuffer.wrap("admin-password".getBytes(StandardCharsets.UTF_8))));
                assertNull(manager.authenticate(
                        "blocked",
                        ByteBuffer.wrap("pass1".getBytes(StandardCharsets.UTF_8))));
            } finally {
                admin.createStatement().execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
            }
        } finally {
            scheduler.shutdownNow();
        }
    }

    private static void seedSchema(final Connection connection, final String schema) throws Exception {
        try (final Statement statement = connection.createStatement()) {
            statement.execute("SET search_path TO " + schema);
            statement.execute(
                    "CREATE TABLE hivemq_rbac_user (" +
                            "id bigserial PRIMARY KEY, " +
                            "username varchar(255) NOT NULL UNIQUE, " +
                            "password varchar(512) NOT NULL, " +
                            "is_active boolean NOT NULL DEFAULT TRUE, " +
                            "description text NOT NULL DEFAULT '', " +
                            "created_at timestamptz NOT NULL DEFAULT now(), " +
                            "updated_at timestamptz NOT NULL DEFAULT now())");
            statement.execute(
                    "CREATE TABLE hivemq_rbac_role (" +
                            "id bigserial PRIMARY KEY, " +
                            "name varchar(150) NOT NULL UNIQUE, " +
                            "description text NOT NULL DEFAULT '', " +
                            "created_at timestamptz NOT NULL DEFAULT now(), " +
                            "updated_at timestamptz NOT NULL DEFAULT now())");
            statement.execute(
                    "CREATE TABLE hivemq_rbac_permission (" +
                            "id bigserial PRIMARY KEY, " +
                            "role_id bigint NOT NULL REFERENCES hivemq_rbac_role(id) ON DELETE CASCADE, " +
                            "topic text NOT NULL, " +
                            "activity varchar(16) NOT NULL, " +
                            "qos varchar(16) NOT NULL, " +
                            "retain varchar(16) NOT NULL, " +
                            "shared_subscription varchar(16) NOT NULL, " +
                            "shared_group varchar(255) NOT NULL, " +
                            "position integer NOT NULL CHECK (position >= 0))");
            statement.execute(
                    "CREATE TABLE hivemq_rbac_user_role (" +
                            "id bigserial PRIMARY KEY, " +
                            "user_id bigint NOT NULL REFERENCES hivemq_rbac_user(id) ON DELETE CASCADE, " +
                            "role_id bigint NOT NULL REFERENCES hivemq_rbac_role(id) ON DELETE CASCADE, " +
                            "CONSTRAINT uniq_hivemq_rbac_user_role UNIQUE (user_id, role_id))");
            statement.execute("INSERT INTO hivemq_rbac_role (id, name) VALUES (1, 'role1'), (2, 'empty-role'), (3, 'superuser')");
            statement.execute("SELECT setval('hivemq_rbac_role_id_seq', 3)");
            statement.execute(
                    "INSERT INTO hivemq_rbac_permission " +
                            "(role_id, topic, activity, qos, retain, shared_subscription, shared_group, position) VALUES " +
                            "(1, 'outgoing/${{clientid}}', 'PUBLISH', 'ALL', 'RETAINED', 'ALL', '#', 20), " +
                            "(1, 'data/${{clientid}}/#', 'ALL', 'ALL', 'ALL', 'ALL', '#', 10), " +
                            "(1, 'incoming/${{username}}/actions', 'SUBSCRIBE', 'ALL', 'ALL', 'ALL', '#', 30), " +
                            "(3, '#', 'ALL', 'ALL', 'ALL', 'ALL', '#', 0)");
            statement.execute(
                    "INSERT INTO hivemq_rbac_user (id, username, password, is_active) VALUES " +
                            "(1, 'user1', '" + STORED_PASS1 + "', TRUE), " +
                            "(2, 'admin-user', '" + STORED_ADMIN + "', TRUE), " +
                            "(3, 'blocked', '" + STORED_PASS1 + "', FALSE)");
            statement.execute("SELECT setval('hivemq_rbac_user_id_seq', 3)");
            statement.execute(
                    "INSERT INTO hivemq_rbac_user_role (user_id, role_id) VALUES " +
                            "(1, 1), (1, 2), (2, 3), (3, 1)");
        }
    }

    private static String env(final String name, final String fallback) {
        final var value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }
}

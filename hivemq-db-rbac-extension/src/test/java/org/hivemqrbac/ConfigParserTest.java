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

import org.hivemqrbac.config.ConfigParser;
import org.hivemqrbac.config.PasswordType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigParserTest {

    @Test
    void parsesValidConfiguration(@TempDir final Path extensionHome) throws IOException {
        writeConfig(extensionHome, "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" +
                "<extension-configuration>\n" +
                "    <credentials-reload-interval>15</credentials-reload-interval>\n" +
                "    <password-type>PLAIN</password-type>\n" +
                "    <next-extension-instead-of-fail>true</next-extension-instead-of-fail>\n" +
                "    <listener-names>\n" +
                "        <listener-name>tcp-1</listener-name>\n" +
                "        <listener-name>tcp-2</listener-name>\n" +
                "    </listener-names>\n" +
                "    <database>\n" +
                "        <host>db.example</host>\n" +
                "        <port>15432</port>\n" +
                "        <name>rbac_db</name>\n" +
                "        <user>rbac_user</user>\n" +
                "        <password>secret</password>\n" +
                "        <schema>rbac</schema>\n" +
                "        <ssl-mode>require</ssl-mode>\n" +
                "        <connection-timeout-seconds>3</connection-timeout-seconds>\n" +
                "        <socket-timeout-seconds>7</socket-timeout-seconds>\n" +
                "    </database>\n" +
                "</extension-configuration>\n");

        final var config = ConfigParser.load(extensionHome);

        assertNull(config.configurationError());
        assertEquals(15, config.reloadIntervalSeconds());
        assertEquals(PasswordType.PLAIN, config.passwordType());
        assertTrue(config.nextExtensionInsteadOfFail());
        assertEquals(Set.of("tcp-1", "tcp-2"), config.listenerNames());
        assertNotNull(config.database());
        assertEquals("db.example", config.database().host());
        assertEquals(15432, config.database().port());
        assertEquals("rbac_db", config.database().name());
        assertEquals("rbac_user", config.database().user());
        assertEquals("rbac", config.database().schema());
        assertEquals("require", config.database().sslMode());
        final var url = config.database().jdbcUrl();
        assertTrue(url.contains("currentSchema=rbac"));
        assertTrue(url.contains("sslmode=require"));
        assertTrue(url.contains("connectTimeout=3"));
        assertTrue(url.contains("socketTimeout=7"));
    }

    @Test
    void failsClosedWhenConfigIsMissing(@TempDir final Path extensionHome) {
        final var config = ConfigParser.load(extensionHome);
        assertNull(config.database());
        assertNotNull(config.configurationError());
        assertFalse(config.nextExtensionInsteadOfFail());
    }

    @Test
    void failsClosedWhenDatabaseConfigIsMissing(@TempDir final Path extensionHome) throws IOException {
        writeConfig(extensionHome, "<extension-configuration>\n" +
                "    <password-type>HASHED</password-type>\n" +
                "</extension-configuration>\n");
        final var config = ConfigParser.load(extensionHome);
        assertNull(config.database());
        assertNotNull(config.configurationError());
    }

    @Test
    void failsClosedOnInvalidDatabasePort(@TempDir final Path extensionHome) throws IOException {
        writeConfig(extensionHome, "<extension-configuration>\n" +
                "    <database>\n" +
                "        <host>localhost</host>\n" +
                "        <port>70000</port>\n" +
                "        <name>rbac</name>\n" +
                "        <user>user</user>\n" +
                "    </database>\n" +
                "</extension-configuration>\n");
        final var config = ConfigParser.load(extensionHome);
        assertNull(config.database());
        assertNotNull(config.configurationError());
    }

    @Test
    void failsClosedOnMalformedXml(@TempDir final Path extensionHome) throws IOException {
        writeConfig(extensionHome, "<extension-configuration><database>");
        final var config = ConfigParser.load(extensionHome);
        assertNull(config.database());
        assertNotNull(config.configurationError());
    }

    @Test
    void usesDefaultsAndLegacyLocation(@TempDir final Path extensionHome) throws IOException {
        Files.writeString(extensionHome.resolve("extension-config.xml"),
                "<extension-configuration>\n" +
                        "    <credentials-reload-interval>0</credentials-reload-interval>\n" +
                        "    <database>\n" +
                        "        <host>localhost</host>\n" +
                        "        <name>rbac</name>\n" +
                        "        <user>user</user>\n" +
                        "    </database>\n" +
                        "</extension-configuration>\n");
        final var config = ConfigParser.load(extensionHome);
        assertEquals(60, config.reloadIntervalSeconds());
        assertEquals(PasswordType.HASHED, config.passwordType());
        assertFalse(config.nextExtensionInsteadOfFail());
        assertNotNull(config.database());
        assertEquals(5432, config.database().port());
        assertEquals("prefer", config.database().sslMode());
    }

    private static void writeConfig(final Path extensionHome, final String xml) throws IOException {
        final var confDir = Files.createDirectories(extensionHome.resolve("conf"));
        Files.writeString(confDir.resolve("config.xml"), xml);
    }
}

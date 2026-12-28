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
 * Modified by HiveMQ DB RBAC contributors in 2026: replaced XML/JAXB credentials
 * parsing with fail-closed parsing of the extension configuration including the
 * PostgreSQL database connection settings.
 */

package org.hivemqrbac.config;

import org.hivemqrbac.ExtensionConstants;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ConfigParser {

    private static final @NotNull Logger LOG = LoggerFactory.getLogger(ConfigParser.class);
    private static final @NotNull Pattern ENV_PLACEHOLDER = Pattern.compile("\\$\\{([A-Za-z_][A-Za-z0-9_]*)}");
    private static final @NotNull Set<String> VALID_SSL_MODES =
            Set.of("disable", "allow", "prefer", "require", "verify-ca", "verify-full");

    private ConfigParser() {
    }

    public static @NotNull ExtensionConfig load(final @NotNull Path extensionHome) {
        final var configPath = resolveConfigPath(extensionHome);
        if (!Files.exists(configPath)) {
            return ExtensionConfig.failClosed("Configuration file " + configPath + " is missing");
        }
        if (!Files.isReadable(configPath)) {
            return ExtensionConfig.failClosed("Configuration file " + configPath + " is not readable");
        }
        try {
            final var document = parseXml(configPath);
            final var root = document.getDocumentElement();
            if (root == null || !"extension-configuration".equals(root.getTagName())) {
                return ExtensionConfig.failClosed("Root element of " + configPath + " must be <extension-configuration>");
            }

            var reloadInterval = parseInt(childText(root, "credentials-reload-interval"), 60);
            if (reloadInterval < 1) {
                LOG.warn("Credentials reload interval must be greater than 0, using default interval 60");
                reloadInterval = 60;
            }

            final var passwordTypeText = childText(root, "password-type");
            final var passwordType = parsePasswordType(passwordTypeText);
            if (passwordType == null) {
                LOG.warn("Unknown password type '{}', using default type HASHED", passwordTypeText);
            }

            final var nextExtensionInsteadOfFail = Boolean.parseBoolean(
                    firstNonBlank(childText(root, "next-extension-instead-of-fail"), "false"));

            final var listenerNames = parseListenerNames(root);
            final var database = parseDatabase(root);
            if (database == null) {
                return ExtensionConfig.failClosed("Database configuration is missing or invalid in " + configPath);
            }
            return new ExtensionConfig(
                    reloadInterval,
                    listenerNames,
                    passwordType == null ? PasswordType.HASHED : passwordType,
                    nextExtensionInsteadOfFail,
                    database,
                    null);
        } catch (final Exception e) {
            LOG.error("Could not read extension configuration from {}: {}", configPath, e.getMessage());
            return ExtensionConfig.failClosed("Could not read configuration: " + e.getMessage());
        }
    }

    private static @NotNull Path resolveConfigPath(final @NotNull Path extensionHome) {
        final var legacy = extensionHome.resolve(ExtensionConstants.EXTENSION_CONFIG_LEGACY_LOCATION).toAbsolutePath();
        if (Files.exists(legacy)) {
            LOG.warn("{}: configuration is at the legacy location '{}', preferring '{}' instead",
                    ExtensionConstants.EXTENSION_NAME,
                    legacy,
                    extensionHome.resolve(ExtensionConstants.EXTENSION_CONFIG_LOCATION).toAbsolutePath());
            return legacy;
        }
        return extensionHome.resolve(ExtensionConstants.EXTENSION_CONFIG_LOCATION).toAbsolutePath();
    }

    private static @NotNull Document parseXml(final @NotNull Path path) throws Exception {
        final var factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);
        factory.setNamespaceAware(false);
        final var builder = factory.newDocumentBuilder();
        try (final var inputStream = Files.newInputStream(path)) {
            return builder.parse(inputStream);
        }
    }

    private static @Nullable DatabaseConfig parseDatabase(final @NotNull Element root) {
        final var element = directChild(root, "database");
        if (element == null) {
            return null;
        }
        final var host = resolveEnv(firstNonBlank(childText(element, "host"), "localhost"));
        final var port = parseInt(resolveEnv(firstNonBlank(childText(element, "port"), "5432")), -1);
        final var name = resolveEnv(childText(element, "name"));
        final var user = resolveEnv(childText(element, "user"));
        var password = resolveEnv(childText(element, "password"));
        if (password == null || password.isEmpty()) {
            final var environmentPassword = System.getenv("HIVEMQ_RBAC_DB_PASSWORD");
            if (environmentPassword != null) {
                password = environmentPassword;
            }
        }
        final var schema = resolveEnv(childText(element, "schema"));
        final var sslMode = resolveEnv(firstNonBlank(childText(element, "ssl-mode"), "prefer"))
                .toLowerCase(Locale.ROOT);
        final var connectionTimeout = parseInt(
                resolveEnv(firstNonBlank(childText(element, "connection-timeout-seconds"), "5")), 5);
        final var socketTimeout = parseInt(
                resolveEnv(firstNonBlank(childText(element, "socket-timeout-seconds"), "10")), 10);

        if (host == null || host.isBlank()) {
            LOG.error("Database host must not be empty");
            return null;
        }
        if (port < 1 || port > 65535) {
            LOG.error("Database port must be between 1 and 65535");
            return null;
        }
        if (name == null || name.isBlank()) {
            LOG.error("Database name must not be empty");
            return null;
        }
        if (user == null || user.isBlank()) {
            LOG.error("Database user must not be empty");
            return null;
        }
        if (!VALID_SSL_MODES.contains(sslMode)) {
            LOG.error("Unsupported database ssl-mode '{}'", sslMode);
            return null;
        }
        if (connectionTimeout < 1 || socketTimeout < 1) {
            LOG.error("Database timeouts must be greater than 0");
            return null;
        }
        return new DatabaseConfig(
                host,
                port,
                name,
                user,
                password == null ? "" : password,
                schema,
                sslMode,
                connectionTimeout,
                socketTimeout);
    }

    private static @Nullable Set<String> parseListenerNames(final @NotNull Element root) {
        final var wrapper = directChild(root, "listener-names");
        if (wrapper == null) {
            return null;
        }
        final var names = new LinkedHashSet<String>();
        final var children = wrapper.getChildNodes();
        for (var i = 0; i < children.getLength(); i++) {
            final var node = children.item(i);
            if (node.getNodeType() == Node.ELEMENT_NODE && "listener-name".equals(node.getNodeName())) {
                final var value = node.getTextContent();
                if (value != null && !value.isBlank()) {
                    names.add(value.trim());
                }
            }
        }
        return names.isEmpty() ? null : names;
    }

    private static @Nullable PasswordType parsePasswordType(final @Nullable String value) {
        if (value == null || value.isBlank()) {
            return PasswordType.HASHED;
        }
        try {
            return PasswordType.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (final IllegalArgumentException e) {
            return null;
        }
    }

    private static int parseInt(final @Nullable String value, final int defaultValue) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (final NumberFormatException e) {
            return defaultValue;
        }
    }

    private static @Nullable String childText(final @NotNull Element parent, final @NotNull String name) {
        final var child = directChild(parent, name);
        if (child == null) {
            return null;
        }
        final var text = child.getTextContent();
        return text == null ? null : text.trim();
    }

    private static @Nullable Element directChild(final @NotNull Element parent, final @NotNull String name) {
        final NodeList children = parent.getChildNodes();
        for (var i = 0; i < children.getLength(); i++) {
            final var node = children.item(i);
            if (node.getNodeType() == Node.ELEMENT_NODE && name.equals(node.getNodeName())) {
                return (Element) node;
            }
        }
        return null;
    }

    private static @Nullable String firstNonBlank(final @Nullable String value, final @NotNull String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private static @Nullable String resolveEnv(final @Nullable String value) {
        if (value == null) {
            return null;
        }
        final Matcher matcher = ENV_PLACEHOLDER.matcher(value);
        final var result = new StringBuilder();
        while (matcher.find()) {
            final var environmentValue = System.getenv(matcher.group(1));
            matcher.appendReplacement(result, Matcher.quoteReplacement(environmentValue == null ? "" : environmentValue));
        }
        matcher.appendTail(result);
        return result.toString();
    }
}

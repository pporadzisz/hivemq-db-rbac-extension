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
 * Modified by HiveMQ DB RBAC contributors in 2026: starts the PostgreSQL-backed
 * credentials manager and registers a fail-closed authenticator provider.
 */

package org.hivemqrbac;

import com.hivemq.extension.sdk.api.ExtensionMain;
import com.hivemq.extension.sdk.api.parameter.ExtensionStartInput;
import com.hivemq.extension.sdk.api.parameter.ExtensionStartOutput;
import com.hivemq.extension.sdk.api.parameter.ExtensionStopInput;
import com.hivemq.extension.sdk.api.parameter.ExtensionStopOutput;
import com.hivemq.extension.sdk.api.services.Services;
import org.hivemqrbac.config.ConfigParser;
import org.hivemqrbac.config.ExtensionConfig;
import org.hivemqrbac.credentials.CredentialsManager;
import org.hivemqrbac.credentials.PostgresCredentialsRepository;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@SuppressWarnings("unused")
public class PostgresRbacMain implements ExtensionMain {

    private static final @NotNull Logger LOG = LoggerFactory.getLogger(PostgresRbacMain.class);

    private volatile CredentialsManager credentialsManager;

    @Override
    public void extensionStart(
            final @NotNull ExtensionStartInput extensionStartInput,
            final @NotNull ExtensionStartOutput extensionStartOutput) {
        LOG.info("Starting {} extension.", ExtensionConstants.EXTENSION_NAME);
        ExtensionConfig extensionConfig = null;
        try {
            final var extensionHome = extensionStartInput.getExtensionInformation().getExtensionHomeFolder().toPath();
            extensionConfig = ConfigParser.load(extensionHome);
            final var repository = extensionConfig.database() == null ? null :
                    new PostgresCredentialsRepository(extensionConfig.database());
            final var manager = new CredentialsManager(
                    extensionConfig,
                    repository,
                    Services.extensionExecutorService());
            manager.start();
            credentialsManager = manager;
            Services.securityRegistry()
                    .setAuthenticatorProvider(new PostgresAuthenticatorProvider(manager, extensionConfig));
        } catch (final Exception e) {
            LOG.error("Could not start {} extension; authentication will fail closed", ExtensionConstants.EXTENSION_NAME, e);
            if (extensionConfig == null) {
                extensionConfig = ExtensionConfig.failClosed("Extension startup failed: " + e.getMessage());
            }
            final var failClosedManager = new CredentialsManager(
                    extensionConfig,
                    null,
                    Services.extensionExecutorService());
            credentialsManager = failClosedManager;
            Services.securityRegistry()
                    .setAuthenticatorProvider(new PostgresAuthenticatorProvider(failClosedManager, extensionConfig));
        }
    }

    @Override
    public void extensionStop(
            final @NotNull ExtensionStopInput extensionStopInput,
            final @NotNull ExtensionStopOutput extensionStopOutput) {
        LOG.info("Stopping {} extension.", ExtensionConstants.EXTENSION_NAME);
        final var manager = credentialsManager;
        if (manager != null) {
            manager.stop();
        }
    }
}

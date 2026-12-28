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
 * Modified by HiveMQ DB RBAC contributors in 2026: renamed and wired to the
 * PostgreSQL-backed CredentialsManager.
 */

package org.hivemqrbac;

import com.hivemq.extension.sdk.api.auth.Authenticator;
import com.hivemq.extension.sdk.api.auth.parameter.AuthenticatorProviderInput;
import com.hivemq.extension.sdk.api.services.auth.provider.AuthenticatorProvider;
import org.hivemqrbac.config.ExtensionConfig;
import org.hivemqrbac.credentials.CredentialsManager;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

final class PostgresAuthenticatorProvider implements AuthenticatorProvider {

    private final @NotNull PostgresAuthenticator authenticator;

    PostgresAuthenticatorProvider(
            final @NotNull CredentialsManager credentialsManager,
            final @NotNull ExtensionConfig extensionConfig) {
        this.authenticator = new PostgresAuthenticator(credentialsManager, extensionConfig);
    }

    @Override
    public @Nullable Authenticator getAuthenticator(final @NotNull AuthenticatorProviderInput authenticatorProviderInput) {
        // The authenticator is thread-safe and can be shared between all clients.
        return authenticator;
    }
}

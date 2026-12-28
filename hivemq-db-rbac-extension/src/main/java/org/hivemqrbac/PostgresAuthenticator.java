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
 * Modified by HiveMQ DB RBAC contributors in 2026: authentication and default
 * topic permissions are now resolved from PostgreSQL-backed credentials.
 */

package org.hivemqrbac;

import com.hivemq.extension.sdk.api.auth.SimpleAuthenticator;
import com.hivemq.extension.sdk.api.auth.parameter.SimpleAuthInput;
import com.hivemq.extension.sdk.api.auth.parameter.SimpleAuthOutput;
import com.hivemq.extension.sdk.api.packets.auth.DefaultAuthorizationBehaviour;
import com.hivemq.extension.sdk.api.packets.connect.ConnackReasonCode;
import org.hivemqrbac.config.ExtensionConfig;
import org.hivemqrbac.credentials.CredentialsManager;
import org.jetbrains.annotations.NotNull;

final class PostgresAuthenticator implements SimpleAuthenticator {

    private final @NotNull CredentialsManager credentialsManager;
    private final @NotNull ExtensionConfig extensionConfig;

    PostgresAuthenticator(
            final @NotNull CredentialsManager credentialsManager,
            final @NotNull ExtensionConfig extensionConfig) {
        this.credentialsManager = credentialsManager;
        this.extensionConfig = extensionConfig;
    }

    @Override
    public void onConnect(
            final @NotNull SimpleAuthInput simpleAuthInput,
            final @NotNull SimpleAuthOutput simpleAuthOutput) {
        final var nextExtensionInsteadOfFail = extensionConfig.nextExtensionInsteadOfFail();
        final var listenerNames = extensionConfig.listenerNames();
        final var connectedListenerOptional = simpleAuthInput.getConnectionInformation().getListener();
        if (listenerNames != null && !listenerNames.isEmpty() && connectedListenerOptional.isPresent()) {
            final var connectedListenerName = connectedListenerOptional.get().getName();
            if (!listenerNames.contains(connectedListenerName)) {
                simpleAuthOutput.nextExtensionOrDefault();
                return;
            }
        }

        final var userNameOptional = simpleAuthInput.getConnectPacket().getUserName();
        final var passwordOptional = simpleAuthInput.getConnectPacket().getPassword();
        if (userNameOptional.isEmpty() || passwordOptional.isEmpty()) {
            failOrDelegate(
                    simpleAuthOutput,
                    nextExtensionInsteadOfFail,
                    ConnackReasonCode.BAD_USER_NAME_OR_PASSWORD,
                    "Authentication failed because username or password are missing");
            return;
        }

        final var userName = userNameOptional.get();
        final var clientId = simpleAuthInput.getClientInformation().getClientId();
        if (clientId.contains("#") || clientId.contains("+")) {
            failOrDelegate(
                    simpleAuthOutput,
                    nextExtensionInsteadOfFail,
                    ConnackReasonCode.CLIENT_IDENTIFIER_NOT_VALID,
                    "The characters '#' and '+' are not allowed in the client identifier");
            return;
        }
        if (userName.contains("#") || userName.contains("+")) {
            failOrDelegate(
                    simpleAuthOutput,
                    nextExtensionInsteadOfFail,
                    ConnackReasonCode.BAD_USER_NAME_OR_PASSWORD,
                    "The characters '#' and '+' are not allowed in the username");
            return;
        }

        final var roles = credentialsManager.authenticate(userName, passwordOptional.get());
        if (roles == null || roles.isEmpty()) {
            failOrDelegate(
                    simpleAuthOutput,
                    nextExtensionInsteadOfFail,
                    ConnackReasonCode.NOT_AUTHORIZED,
                    "Authentication failed because of invalid credentials");
            return;
        }

        final var topicPermissions = credentialsManager.getPermissions(clientId, userName, roles);
        simpleAuthOutput.getDefaultPermissions().addAll(topicPermissions);
        simpleAuthOutput.getDefaultPermissions().setDefaultBehaviour(DefaultAuthorizationBehaviour.DENY);
        simpleAuthOutput.authenticateSuccessfully();
    }

    private static void failOrDelegate(
            final @NotNull SimpleAuthOutput simpleAuthOutput,
            final boolean nextExtensionInsteadOfFail,
            final @NotNull ConnackReasonCode reasonCode,
            final @NotNull String reasonString) {
        if (nextExtensionInsteadOfFail) {
            simpleAuthOutput.nextExtensionOrDefault();
        } else {
            simpleAuthOutput.failAuthentication(reasonCode, reasonString);
        }
    }
}

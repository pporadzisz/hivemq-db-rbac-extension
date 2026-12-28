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
 * Modified by HiveMQ DB RBAC contributors in 2026: reimplemented substitution
 * without the Apache Commons Text dependency while preserving ${{clientid}}
 * and ${{username}} behaviour.
 */

package org.hivemqrbac.security;

import org.jetbrains.annotations.NotNull;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Substitution {

    private static final @NotNull Pattern PATTERN =
            Pattern.compile("\\$\\{\\{([^{}]+)\\}\\}", Pattern.CASE_INSENSITIVE);
    private static final char ESCAPE_CHAR = '\u00a7';

    private Substitution() {
    }

    public static @NotNull String substitute(
            final @NotNull String topic,
            final @NotNull String clientId,
            final @NotNull String username) {
        final Matcher matcher = PATTERN.matcher(topic);
        final var result = new StringBuilder();
        var lastEnd = 0;
        while (matcher.find()) {
            final var start = matcher.start();
            if (start > 0 && topic.charAt(start - 1) == ESCAPE_CHAR) {
                // Keep the placeholder literally, but remove the escape marker.
                result.append(topic, lastEnd, start - 1).append(topic, start, matcher.end());
                lastEnd = matcher.end();
                continue;
            }
            result.append(topic, lastEnd, start);
            final var key = matcher.group(1).toLowerCase(Locale.ROOT);
            if ("clientid".equals(key)) {
                result.append(clientId);
            } else if ("username".equals(key)) {
                result.append(username);
            } else {
                result.append(topic, start, matcher.end());
            }
            lastEnd = matcher.end();
        }
        result.append(topic, lastEnd, topic.length());
        return result.toString();
    }
}

/*
 * Copyright 2019-present HiveMQ GmbH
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
 *
 * Modified by HiveMQ DB RBAC contributors in 2026: ported the standalone password
 * generator to the HiveMQ DB RBAC extension and removed the JCommander and
 * Commons Lang dependencies so the generated hashes remain compatible with
 * django-hivemq-rbac.
 */

package org.hivemqrbac.generator;

import org.hivemqrbac.security.Hashing;
import org.jetbrains.annotations.NotNull;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

public final class PasswordGenerator {

    private static final char[] ALPHANUMERIC =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789".toCharArray();

    private PasswordGenerator() {
    }

    public static void main(final @NotNull String @NotNull [] args) {
        String password = null;
        String salt = null;
        var iterations = 100;
        var quiet = false;

        for (var i = 0; i < args.length; i++) {
            final var argument = args[i];
            try {
                switch (argument) {
                    case "-p":
                    case "--password":
                        password = requireValue(args, ++i, argument);
                        break;
                    case "-s":
                    case "--salt":
                        salt = requireValue(args, ++i, argument);
                        break;
                    case "-i":
                    case "--iterations":
                        iterations = Integer.parseInt(requireValue(args, ++i, argument));
                        break;
                    case "-q":
                        quiet = true;
                        break;
                    case "--help":
                    case "-h":
                        printUsage();
                        return;
                    default:
                        System.err.println("Unknown argument: " + argument);
                        printUsage();
                        System.exit(1);
                        return;
                }
            } catch (final IllegalArgumentException e) {
                System.err.println(e.getMessage());
                printUsage();
                System.exit(1);
                return;
            }
        }

        if (password == null || password.isEmpty()) {
            System.err.println("Required password parameter is missing. Use --password <password>.");
            printUsage();
            System.exit(1);
            return;
        }
        if (iterations < 1) {
            System.err.println("Iterations must be larger than 0");
            System.exit(1);
            return;
        }
        if (salt == null) {
            salt = randomSalt();
        }
        final var passwordBytes = password.getBytes(StandardCharsets.UTF_8);
        final var saltBytes = salt.getBytes(StandardCharsets.UTF_8);
        final var hash = Hashing.createHash(passwordBytes, saltBytes, iterations);
        final var encodedSalt = Base64.getEncoder().encodeToString(saltBytes);
        final var encodedHash = Base64.getEncoder().encodeToString(hash);
        if (!quiet) {
            System.out.println("Add the following string as password in the HiveMQ RBAC user table:");
            System.out.println("----------------------------------------------------------------------------");
        }
        System.out.println(encodedSalt + ":" + iterations + ":" + encodedHash);
    }

    private static @NotNull String requireValue(
            final @NotNull String[] args,
            final int index,
            final @NotNull String option) {
        if (index >= args.length) {
            throw new IllegalArgumentException("Missing value for " + option);
        }
        return args[index];
    }

    private static @NotNull String randomSalt() {
        final var random = new SecureRandom();
        final var salt = new StringBuilder(32);
        for (var i = 0; i < 32; i++) {
            salt.append(ALPHANUMERIC[random.nextInt(ALPHANUMERIC.length)]);
        }
        return salt.toString();
    }

    private static void printUsage() {
        System.err.println("Usage: java -jar <extension-jar> --password <password> [--salt <salt>] " +
                "[--iterations <n>] [-q]");
    }
}

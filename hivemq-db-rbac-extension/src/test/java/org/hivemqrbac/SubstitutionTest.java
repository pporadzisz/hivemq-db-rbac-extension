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

import org.hivemqrbac.security.Substitution;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SubstitutionTest {

    @Test
    void substitutesClientIdAndUsernameCaseInsensitively() {
        assertEquals("data/client-1/#", Substitution.substitute("data/${{clientid}}/#", "client-1", "alice"));
        assertEquals("incoming/alice/actions",
                Substitution.substitute("incoming/${{username}}/actions", "client-1", "alice"));
        assertEquals("a/client-1/alice", Substitution.substitute("a/${{CLIENTID}}/${{UserName}}", "client-1", "alice"));
    }

    @Test
    void preservesUnknownAndEscapedPlaceholders() {
        assertEquals("x/${{unknown}}/y", Substitution.substitute("x/${{unknown}}/y", "c", "u"));
        assertEquals("x/${{clientid}}/y", Substitution.substitute("x/\u00a7${{clientid}}/y", "c", "u"));
    }

    @Test
    void quotesRegexCharactersInValues() {
        assertEquals("data/a$1b/own", Substitution.substitute("data/${{clientid}}/own", "a$1b", "u"));
    }
}

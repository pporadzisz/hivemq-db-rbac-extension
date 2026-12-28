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

import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class RoleRecord {

    private final long id;
    private final @NotNull String name;
    private final @NotNull List<PermissionRecord> permissions;

    public RoleRecord(final long id, final @NotNull String name, final @NotNull List<PermissionRecord> permissions) {
        this.id = id;
        this.name = name;
        this.permissions = Collections.unmodifiableList(new ArrayList<>(permissions));
    }

    public long id() {
        return id;
    }

    public @NotNull String name() {
        return name;
    }

    public @NotNull List<PermissionRecord> permissions() {
        return permissions;
    }

    @Override
    public @NotNull String toString() {
        return "RoleRecord{" + "id=" + id + ", name='" + name + '\'' + ", permissions=" + permissions + '}';
    }
}

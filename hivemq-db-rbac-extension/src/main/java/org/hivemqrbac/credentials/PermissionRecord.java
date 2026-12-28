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

import com.hivemq.extension.sdk.api.auth.parameter.TopicPermission;
import org.jetbrains.annotations.NotNull;

public final class PermissionRecord {

    private final @NotNull String topic;
    private final @NotNull TopicPermission.MqttActivity activity;
    private final @NotNull TopicPermission.Qos qos;
    private final @NotNull TopicPermission.Retain retain;
    private final @NotNull TopicPermission.SharedSubscription sharedSubscription;
    private final @NotNull String sharedGroup;

    public PermissionRecord(
            final @NotNull String topic,
            final @NotNull TopicPermission.MqttActivity activity,
            final @NotNull TopicPermission.Qos qos,
            final @NotNull TopicPermission.Retain retain,
            final @NotNull TopicPermission.SharedSubscription sharedSubscription,
            final @NotNull String sharedGroup) {
        this.topic = topic;
        this.activity = activity;
        this.qos = qos;
        this.retain = retain;
        this.sharedSubscription = sharedSubscription;
        this.sharedGroup = sharedGroup;
    }

    public @NotNull String topic() {
        return topic;
    }

    public @NotNull TopicPermission.MqttActivity activity() {
        return activity;
    }

    public @NotNull TopicPermission.Qos qos() {
        return qos;
    }

    public @NotNull TopicPermission.Retain retain() {
        return retain;
    }

    public @NotNull TopicPermission.SharedSubscription sharedSubscription() {
        return sharedSubscription;
    }

    public @NotNull String sharedGroup() {
        return sharedGroup;
    }

    @Override
    public @NotNull String toString() {
        return "PermissionRecord{" + "topic='" + topic + '\'' + ", activity=" + activity + ", qos=" + qos +
                ", retain=" + retain + ", sharedSubscription=" + sharedSubscription + ", sharedGroup='" + sharedGroup +
                '\'' + '}';
    }
}

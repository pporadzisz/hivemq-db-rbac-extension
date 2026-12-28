# HiveMQ DB RBAC Extension

A HiveMQ 4.x extension that authenticates MQTT clients and authorizes topic
permissions using users, roles and permissions stored in PostgreSQL tables.
The tables are managed by the companion Django package `django-hivemq-rbac`
(installable via `pip`, with Django admin support).

This project is derived from the Apache-2.0 licensed
[HiveMQ File RBAC Extension](https://github.com/hivemq/hivemq-file-rbac-extension)
(see `NOTICE` and `LICENSE`). It keeps the same topic-permission semantics,
password hash format, substitution rules and configuration options, while
replacing the XML credentials file with a PostgreSQL data source.

## Features

- Username/password authentication for MQTT clients against PostgreSQL
- Fine-grained topic permissions: activity, QoS, retain, shared subscriptions
- Role-based permissions with `${{clientid}}` and `${{username}}` substitution
- Configurable periodic reload of the RBAC snapshot from PostgreSQL
- `HASHED` (PBKDF2-HMAC-SHA512, compatible with the original extension) and `PLAIN` passwords
- Fail-closed behaviour when the configuration/database is unavailable
- Listener filtering and `next-extension-instead-of-fail` options
- Standalone password generator built into the JAR

## Build

Requirements: JDK 17 (the build compiles Java 11 bytecode) and network access
for the Gradle wrapper/dependencies.

```bash
cd hivemq-db-rbac-extension
JAVA_HOME=/path/to/jdk-17 ./gradlew clean test hivemqExtensionJar hivemqExtensionZip
```

Outputs:

- `build/hivemq-extension/hivemq-db-rbac-extension-1.0.0.jar` — executable
  fat JAR (contains the PostgreSQL JDBC driver, extension classes, `LICENSE` and `NOTICE`)
- `build/hivemq-extension/hivemq-db-rbac-extension-1.0.0.zip` — deployable
  HiveMQ extension archive (JAR, `conf/config.xml`, `hivemq-extension.xml`, `LICENSE`, `NOTICE`)

### Integration tests with PostgreSQL

Unit tests run without a database:

```bash
JAVA_HOME=/path/to/jdk-17 ./gradlew test
```

The JDBC integration test is enabled by environment variables:

```bash
HIVEMQ_RBAC_PG_TEST=1 \
HIVEMQ_RBAC_PG_HOST=127.0.0.1 HIVEMQ_RBAC_PG_PORT=5432 \
HIVEMQ_RBAC_PG_DB=hivemq_rbac_test HIVEMQ_RBAC_PG_USER=postgres \
HIVEMQ_RBAC_PG_PASSWORD=postgres \
JAVA_HOME=/path/to/jdk-17 ./gradlew test
```

## Installation

1. Build the ZIP or install the `django-hivemq-rbac` package and run
   `python manage.py migrate` to create the tables.
2. Copy the extracted extension archive into HiveMQ's `extensions/` directory:

   ```bash
   unzip hivemq-db-rbac-extension-1.0.0.zip -d /opt/hivemq/extensions/
   ```

   Alternatively place `hivemq-db-rbac-extension-1.0.0.jar`,
   `hivemq-extension.xml` and `conf/config.xml` into a directory under
   `extensions/`.
3. Edit `conf/config.xml` with the PostgreSQL connection settings.
4. Restart HiveMQ or reload the extension.

For container deployments, the ZIP contents can also be placed directly in
`/opt/hivemq/extensions/hivemq-db-rbac-extension/`.

## Configuration (`conf/config.xml`)

```xml
<?xml version="1.0" encoding="UTF-8"?>
<extension-configuration>
    <credentials-reload-interval>60</credentials-reload-interval>

    <!-- Optional listener filter
    <listener-names>
        <listener-name>tcp-listener-1883</listener-name>
    </listener-names> -->

    <!-- HASHED (default) or PLAIN -->
    <password-type>HASHED</password-type>

    <next-extension-instead-of-fail>false</next-extension-instead-of-fail>

    <database>
        <host>localhost</host>
        <port>5432</port>
        <name>hivemq_rbac</name>
        <user>hivemq_rbac</user>
        <password>${HIVEMQ_RBAC_DB_PASSWORD}</password>
        <!-- Optional schema, default is the connection default (usually public) -->
        <schema></schema>
        <!-- disable, allow, prefer, require, verify-ca, verify-full -->
        <ssl-mode>prefer</ssl-mode>
        <connection-timeout-seconds>5</connection-timeout-seconds>
        <socket-timeout-seconds>10</socket-timeout-seconds>
    </database>
</extension-configuration>
```

| Element | Default | Description |
|---|---|---|
| `credentials-reload-interval` | `60` | Interval in seconds between PostgreSQL snapshot reloads. Failed reloads keep the previous snapshot. |
| `listener-names` | all listeners | If set, the extension only handles connections on the listed listeners. |
| `password-type` | `HASHED` | `HASHED` expects `base64(salt):iterations:base64(PBKDF2-HMAC-SHA512)`; `PLAIN` compares plain text. |
| `next-extension-instead-of-fail` | `false` | Delegate failed authentication to the next extension instead of rejecting the client. |
| `database.host` | `localhost` | PostgreSQL host. |
| `database.port` | `5432` | PostgreSQL port (1–65535). |
| `database.name` | required | Database name. |
| `database.user` | required | Database user. |
| `database.password` | empty | Password. If empty, `HIVEMQ_RBAC_DB_PASSWORD` is used as fallback. |
| `database.schema` | connection default | Optional PostgreSQL `currentSchema` value. |
| `database.ssl-mode` | `prefer` | One of `disable`, `allow`, `prefer`, `require`, `verify-ca`, `verify-full`. |
| `database.connection-timeout-seconds` | `5` | JDBC connection timeout. |
| `database.socket-timeout-seconds` | `10` | JDBC socket timeout. |

Every configuration text value can contain `${ENV_VAR}` placeholders resolved
from the HiveMQ process environment. If the configuration file is missing or
invalid, the extension starts in fail-closed mode and denies authentication.

The legacy `extension-config.xml` path is also recognised for compatibility.

## PostgreSQL schema

The extension reads these tables (created by `django-hivemq-rbac` migrations):

- `hivemq_rbac_user` — `id`, `username`, `password`, `is_active`, ...
- `hivemq_rbac_role` — `id`, `name`, ...
- `hivemq_rbac_permission` — `id`, `role_id`, `topic`, `activity`, `qos`,
  `retain`, `shared_subscription`, `shared_group`, `position`
- `hivemq_rbac_user_role` — `id`, `user_id`, `role_id`

Only users with `is_active = TRUE` are loaded. Snapshot loading runs in one
`REPEATABLE READ` transaction and swaps the in-memory snapshot atomically only
on success. Permissions are applied in `position, id` order.

Permission values:

- `activity`: `ALL`, `PUBLISH`, `SUBSCRIBE`
- `qos`: `ALL`, `ZERO`, `ONE`, `TWO`, `ZERO_ONE`, `ONE_TWO`, `ZERO_TWO`
- `retain`: `ALL`, `RETAINED`, `NOT_RETAINED`
- `shared_subscription`: `ALL`, `SHARED`, `NOT_SHARED`
- `shared_group`: `#` or a literal shared group name
- `topic`: supports MQTT wildcards `#`/`+`, plus `${{clientid}}` and `${{username}}`

## Password generator

The JAR includes a password generator compatible with both the extension and
the Django package:

```bash
java -jar hivemq-db-rbac-extension-1.0.0.jar --password 'my-password' --iterations 100
# quiet mode: only the stored value
java -jar hivemq-db-rbac-extension-1.0.0.jar -p 'my-password' -q
```

Output format: `base64(salt):iterations:base64(hash)`. Store it in the
`hivemq_rbac_user.password` column. In Django admin you can instead enter a
plain password in the user form and let it generate the same hash.

## License

Licensed under the Apache License, Version 2.0. See `LICENSE` and `NOTICE`.
Files derived from the original HiveMQ File RBAC Extension retain their
copyright headers and include modification notices; `LICENSE` and `NOTICE`
are packaged in both the JAR and the extension ZIP. The bundled PostgreSQL
JDBC driver is BSD-2-Clause licensed; its license and bundled dependency
licenses are included in the JAR under `META-INF/`.

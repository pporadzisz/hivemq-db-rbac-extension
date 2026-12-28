# HiveMQ PostgreSQL RBAC + Django Integration

This repository contains two components built on the original HiveMQ File RBAC
Extension (Apache-2.0 licensed):

1. `hivemq-db-rbac-extension/` — the HiveMQ extension (JAR/ZIP) that
   authenticates MQTT clients and authorizes topics using tables stored in
   PostgreSQL.
2. `django-hivemq-rbac/` — a pip-installable package for Django 4.1.4–6.1.x
   with models, migrations (creating the database tables) and Django admin
   integration.

Build outputs are generated locally in `dist/` (ignored by git) and published
as assets on GitHub Releases:

- `hivemq-db-rbac-extension-1.0.0.jar` — executable fat JAR of the extension
  (includes the PostgreSQL JDBC driver, `LICENSE` and `NOTICE`),
- `hivemq-db-rbac-extension-1.0.0.zip` — extension archive ready to deploy in
  HiveMQ (`extensions/`),
- `django_hivemq_rbac-0.1.0-py3-none-any.whl` — wheel package for
  `pip install` with Django 4.1.4–6.1.x,
- `django_hivemq_rbac-0.1.0.tar.gz` — source distribution for pip.

## License and compliance

The original project is licensed under the Apache License 2.0, and this
solution uses the same license. The following are preserved:

- copyright headers in files derived from the original project,
- modification notices in modified files (Apache-2.0 section 4b requirement),
- `LICENSE` and `NOTICE` files in the repository, JAR, ZIP and Django package
  (sections 4a and 4d requirements),
- attribution and information about the PostgreSQL JDBC driver (BSD-2-Clause)
  and its license notices under `NOTICE` and `META-INF/` in the JAR.

`django-hivemq-rbac` is written from scratch in Python (it does not copy Java
code), but preserves a compatible password hash format and permission
semantics.

## Quick installation

### 1. Django 4.1.4–6.1.x

```bash
python -m pip install dist/django_hivemq_rbac-0.1.0-py3-none-any.whl
```

Add `"hivemq_rbac"` to `INSTALLED_APPS` in `settings.py` (and configure
PostgreSQL), then run:

```bash
python manage.py migrate
```

The tables `hivemq_rbac_user`, `hivemq_rbac_role`,
`hivemq_rbac_permission` and `hivemq_rbac_user_role` are created
automatically. Users, roles and permissions are managed from Django admin.
The user form can generate an extension-compatible password hash.

### 2. HiveMQ

```bash
unzip dist/hivemq-db-rbac-extension-1.0.0.zip -d /opt/hivemq/extensions/
```

Then edit `conf/config.xml` inside the extension directory (host, port,
database, user, password, optionally schema and `ssl-mode`). The password can
be supplied through `${HIVEMQ_RBAC_DB_PASSWORD}` or the
`HIVEMQ_RBAC_DB_PASSWORD` environment variable.

Password generator from the JAR:

```bash
java -jar dist/hivemq-db-rbac-extension-1.0.0.jar --password 'my-password' -q
```

## Rebuilding

```bash
# Extension (requires JDK 17+; compiles Java 11 bytecode)
cd hivemq-db-rbac-extension
JAVA_HOME=/path/to/jdk-17 ./gradlew clean test hivemqExtensionJar hivemqExtensionZip

# Django package
cd ../django-hivemq-rbac
python -m pip install build
python -m build
```

## Verification

During development the following were verified:

- Java unit tests (hashing, configuration, substitutions, credentials manager),
- JDBC integration with PostgreSQL,
- Django 4.1.4, 4.2, 5.0, 5.1, 5.2, 6.0 and 6.1 migrations and tests on SQLite
  and PostgreSQL (all 22 tests pass on each version),
- installation of the pip wheel in a clean Django 4.1.4 environment and table
  creation,
- a full HiveMQ CE 2026.6 + PostgreSQL + Django scenario: user login
  (`user1`/`pass1`, `admin-user`/`admin-password`), rejection of wrong
  passwords and inactive users, and topic permission enforcement (allowed
  PUBLISH and disconnect on PUBLISH to a forbidden topic).

## CI/CD and GitHub publication

Workflows live in `.github/workflows/`:

- `ci.yml` — reusable workflow invoked only by `release.yml`; runs Java tests
  + PostgreSQL integration, builds and verifies the extension JAR/ZIP, tests
  the Django package (Django 4.1.4 on Python 3.8–3.12 and Django 4.2–6.1 on
  Python 3.12, SQLite and PostgreSQL), checks migrations, and builds, validates
  and smoke-tests the wheel/sdist.
- `release.yml` — triggered by a `vMAJOR.MINOR.PATCH` tag (or manually through
  `workflow_dispatch` for an existing tag); verifies the tag matches the
  extension version, runs CI, and publishes a GitHub Release with the JAR,
  ZIP, wheel, sdist, `LICENSE`, `NOTICE` and `SHA256SUMS`.

Regular commits and pull requests do not trigger workflows; CI runs only for a
release tag.

Releasing a new version:

```bash
git tag -a v1.0.0 -m "v1.0.0"
git push origin v1.0.0
```

Artifacts are available in GitHub Releases and can be used in Docker, for
example:

```dockerfile
FROM alpine:3.20 AS unpack
ARG VERSION=1.0.0
RUN apk add --no-cache curl unzip \
    && curl -fsSL -o /tmp/ext.zip \
       "https://github.com/pporadzisz/hivemq-db-rbac-extension/releases/download/v${VERSION}/hivemq-db-rbac-extension-${VERSION}.zip" \
    && unzip -q /tmp/ext.zip -d /ext

FROM hivemq/hivemq-ce:latest
COPY --from=unpack /ext/hivemq-db-rbac-extension /opt/hivemq/extensions/hivemq-db-rbac-extension
```

Optional publication of the Django package to PyPI (`publish-pypi` in
`release.yml`) is disabled by default. Configure Trusted Publishing on PyPI
(workflow `release.yml`, environment `pypi`) and set the repository variable
`PUBLISH_TO_PYPI=true`.

The local `dist/` directory is not meant to be committed — it is listed in
`.gitignore`; artifacts are built and published by GitHub Actions.

Detailed documentation:

- `README.md` — main repository overview
- `hivemq-db-rbac-extension/README.md` — extension configuration, schema,
  password generator and integration tests
- `django-hivemq-rbac/README.md` — Django installation, admin and password
  hashing

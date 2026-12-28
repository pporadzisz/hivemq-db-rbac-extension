# HiveMQ RBAC Extension (PostgreSQL) + Django Admin

[![CI](https://github.com/pporadzisz/hivemq-db-rbac-extension/actions/workflows/ci.yml/badge.svg)](https://github.com/pporadzisz/hivemq-db-rbac-extension/actions/workflows/ci.yml)

A role-based access control (RBAC) solution for HiveMQ that stores MQTT users,
roles and topic permissions in PostgreSQL and manages them from Django admin.

The repository is based on the Apache-2.0 licensed
[HiveMQ File RBAC Extension](https://github.com/hivemq/hivemq-file-rbac-extension).
It keeps the original permission model, substitution rules, password hash
format and listener options, replacing the XML credentials file with a database
backend. See `LICENSE`, `NOTICE` and the attribution files in each subproject.

## Components

| Path | Artifact | Description |
|---|---|---|
| `hivemq-db-rbac-extension/` | `hivemq-db-rbac-extension-<version>.zip` / `.jar` | HiveMQ 4.x extension for authentication and topic authorization using PostgreSQL |
| `django-hivemq-rbac/` | `django_hivemq_rbac-<version>-py3-none-any.whl` / `.tar.gz` | Django 4.1.4–6.1.x package with models, migrations, admin integration and password tooling |

Both artifacts are versioned in this monorepo and published together in
GitHub Releases.

## Quick start

### 1. Django package

```bash
pip install "https://github.com/pporadzisz/hivemq-db-rbac-extension/releases/download/v1.0.0/django_hivemq_rbac-0.1.0-py3-none-any.whl"
```

Add `"hivemq_rbac"` to `INSTALLED_APPS`, configure PostgreSQL and run:

```bash
python manage.py migrate
```

Tables created: `hivemq_rbac_user`, `hivemq_rbac_role`,
`hivemq_rbac_permission`, `hivemq_rbac_user_role`.

See `django-hivemq-rbac/README.md` for admin usage and password hashing.

### 2. HiveMQ extension

Download the extension ZIP from the latest release and unpack it into HiveMQ's
`extensions/` directory:

```bash
curl -fsSL -o /tmp/extension.zip \
  "https://github.com/pporadzisz/hivemq-db-rbac-extension/releases/download/v1.0.0/hivemq-db-rbac-extension-1.0.0.zip"
unzip /tmp/extension.zip -d /opt/hivemq/extensions/
```

Edit `conf/config.xml` inside the extracted extension directory with the
PostgreSQL connection settings, then restart HiveMQ.

Docker example:

```dockerfile
FROM alpine:3.20 AS unpack
ARG VERSION=1.0.0
RUN apk add --no-cache curl unzip \
    && curl -fsSL -o /tmp/ext.zip \
       "https://github.com/pporadzisz/hivemq-db-rbac-extension/releases/download/v${VERSION}/hivemq-db-rbac-extension-${VERSION}.zip" \
    && unzip -q /tmp/ext.zip -d /ext

FROM hivemq/hivemq-ce:latest
COPY --from=unpack /ext/hivemq-db-rbac-extension /opt/hivemq/extensions/hivemq-db-rbac-extension
# Mount or COPY your configured conf/config.xml into the extension directory.
```

See `hivemq-db-rbac-extension/README.md` for configuration options and
the password generator.

## Releases and CI/CD

Workflows live in `.github/workflows/`:

- **`ci.yml`** — reusable workflow invoked only by `release.yml` (no
  branch-push or pull-request runs):
  - Java unit tests and JDBC integration tests against PostgreSQL 16,
  - builds and verifies the HiveMQ extension JAR/ZIP (licenses, service
    descriptor, JDBC driver, password generator vector),
  - Django tests against SQLite and PostgreSQL: Django 4.1.4 on Python
    3.8–3.12, plus Django 4.2, 5.0, 5.1, 5.2, 6.0 and 6.1 on Python 3.12,
  - checks migrations are complete, builds wheel/sdist, validates metadata with
    `twine` and smoke-tests the installed wheel.
- **`release.yml`** — runs on tags matching `vMAJOR.MINOR.PATCH` (or manually
  via `workflow_dispatch` for an existing tag):
  - verifies the tag matches the extension version in
    `hivemq-db-rbac-extension/gradle.properties`,
  - runs the full CI workflow,
  - publishes a GitHub Release with the JAR, ZIP, wheel, sdist, `LICENSE`,
    `NOTICE` files and `SHA256SUMS`.

Regular commits and pull requests do not trigger CI or consume runner minutes;
everything runs only for a release tag.

Creating a release:

```bash
git tag -a v1.0.0 -m "v1.0.0"
git push origin v1.0.0
```

The Django package version is independent and is displayed in the release
summary; bump `django-hivemq-rbac/pyproject.toml` when releasing Python
changes.

### Optional PyPI publishing

The `publish-pypi` job uses PyPI Trusted Publishing and is disabled by default.
To enable it:

1. On PyPI, add a trusted publisher for this GitHub repository using workflow
   `release.yml` and environment `pypi`.
2. Add the repository variable `PUBLISH_TO_PYPI` with value `true`.

Without that variable the release workflow only creates the GitHub Release and
does not contact PyPI.

## Documentation

- `POSTGRES_RBAC_README.md` — PostgreSQL RBAC overview and integration guide
- `hivemq-db-rbac-extension/README.md` — extension configuration,
  schema, password generator and integration tests
- `django-hivemq-rbac/README.md` — Django installation, admin and password
  hashing

## License

Apache License 2.0. See `LICENSE` and `NOTICE`. The original HiveMQ File RBAC
Extension is Copyright 2018-present HiveMQ GmbH and licensed under Apache 2.0.
The bundled PostgreSQL JDBC driver is BSD-2-Clause; its license notices are
included in the extension JAR under `META-INF/`.

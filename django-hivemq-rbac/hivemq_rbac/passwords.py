"""Password hashing compatible with the HiveMQ RBAC extension.

The stored format is ``base64(salt):iterations:base64(hash)`` where ``hash`` is
PBKDF2-HMAC-SHA512 with a 512-bit derived key. This is identical to the format
accepted by the HiveMQ DB RBAC extension (and to the original HiveMQ File
RBAC extension's ``HASHED`` password type).
"""

from __future__ import annotations

import base64
import binascii
import hashlib
import hmac
import secrets
import string
from typing import Optional

from django.conf import settings
from django.core.exceptions import ImproperlyConfigured

DEFAULT_ITERATIONS = 100
DEFAULT_SALT_LENGTH = 32
SALT_ALPHABET = string.ascii_letters + string.digits
HASH_LENGTH_BYTES = 64
PASSWORD_SETTING_NAME = "HIVEMQ_RBAC_PASSWORD_ITERATIONS"


def get_default_iterations() -> int:
    """Return the configured iteration count used when hashing new passwords."""
    try:
        value = getattr(settings, PASSWORD_SETTING_NAME, DEFAULT_ITERATIONS)
    except ImproperlyConfigured:
        value = DEFAULT_ITERATIONS
    try:
        iterations = int(value)
    except (TypeError, ValueError):
        iterations = DEFAULT_ITERATIONS
    return iterations if iterations >= 1 else DEFAULT_ITERATIONS


def generate_salt(length: int = DEFAULT_SALT_LENGTH) -> str:
    """Generate a random alphanumeric salt, matching the original generator."""
    if length < 1:
        raise ValueError("Salt length must be greater than 0")
    return "".join(secrets.choice(SALT_ALPHABET) for _ in range(length))


def hash_password(
    raw_password: str,
    *,
    salt: Optional[str] = None,
    iterations: Optional[int] = None,
) -> str:
    """Hash a plain-text password into the format understood by the extension."""
    if not isinstance(raw_password, str):
        raise TypeError("Password must be a string")
    if salt is None:
        salt = generate_salt()
    elif not isinstance(salt, str) or not salt:
        raise ValueError("Salt must be a non-empty string")
    if iterations is None:
        iterations = get_default_iterations()
    try:
        iterations = int(iterations)
    except (TypeError, ValueError) as exc:
        raise ValueError("Iterations must be an integer") from exc
    if iterations < 1:
        raise ValueError("Iterations must be larger than 0")

    salt_bytes = salt.encode("utf-8")
    derived = hashlib.pbkdf2_hmac(
        "sha512",
        raw_password.encode("utf-8"),
        salt_bytes,
        iterations,
        dklen=HASH_LENGTH_BYTES,
    )
    encoded_salt = base64.b64encode(salt_bytes).decode("ascii")
    encoded_hash = base64.b64encode(derived).decode("ascii")
    return f"{encoded_salt}:{iterations}:{encoded_hash}"


def _split_stored_hash(stored_password: str) -> tuple[bytes, int, bytes]:
    if not isinstance(stored_password, str):
        raise ValueError("Stored password must be a string")
    parts = stored_password.split(":")
    if len(parts) != 3 or not all(parts):
        raise ValueError("Stored password is not a valid hash")
    try:
        salt = base64.b64decode(parts[0], validate=True)
        iterations = int(parts[1])
        expected = base64.b64decode(parts[2], validate=True)
    except (binascii.Error, ValueError) as exc:
        raise ValueError("Stored password is not a valid hash") from exc
    if iterations < 1:
        raise ValueError("Stored password has invalid iteration count")
    if len(expected) != HASH_LENGTH_BYTES:
        raise ValueError("Stored password has an unexpected hash length")
    return salt, iterations, expected


def is_hashed_password(stored_password: str) -> bool:
    """Return True when *stored_password* has the extension's hashed format."""
    try:
        _split_stored_hash(stored_password)
    except ValueError:
        return False
    return True


def verify_hashed_password(raw_password: str, stored_password: str) -> bool:
    """Verify a password against a stored ``salt:iterations:hash`` value."""
    try:
        salt, iterations, expected = _split_stored_hash(stored_password)
    except ValueError:
        return False
    derived = hashlib.pbkdf2_hmac(
        "sha512",
        raw_password.encode("utf-8"),
        salt,
        iterations,
        dklen=HASH_LENGTH_BYTES,
    )
    return hmac.compare_digest(derived, expected)


def verify_password(raw_password: str, stored_password: str) -> bool:
    """Verify against a hashed value, falling back to a constant-time plain check."""
    if is_hashed_password(stored_password):
        return verify_hashed_password(raw_password, stored_password)
    if not isinstance(stored_password, str):
        return False
    return hmac.compare_digest(
        raw_password.encode("utf-8"), stored_password.encode("utf-8")
    )

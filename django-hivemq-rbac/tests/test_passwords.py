from django.test import SimpleTestCase

from hivemq_rbac.passwords import (
    generate_salt,
    hash_password,
    is_hashed_password,
    verify_hashed_password,
    verify_password,
)


class PasswordHashingTests(SimpleTestCase):
    # Vector from the original HiveMQ File RBAC Extension credentials.xml example.
    ORIGINAL_SALT = "XSPQPtRLc3N1kHRGPP4hn92JW7emp8n9"
    ORIGINAL_HASH = (
        "WFNQUVB0UkxjM04xa0hSR1BQNGhuOTJKVzdlbXA4bjk=:100:"
        "FY12nwpUEbBK9EKQ/Aw/rQKSoA7jXsC0HKELwU2mLCVU39bJVK0zf4NemuFeDOHPO4BW1nOjxi6NporkC6rUog=="
    )

    def test_matches_original_hivemq_hash_vector(self):
        stored = hash_password("pass1", salt=self.ORIGINAL_SALT, iterations=100)
        self.assertEqual(stored, self.ORIGINAL_HASH)
        self.assertTrue(verify_hashed_password("pass1", self.ORIGINAL_HASH))
        self.assertFalse(verify_hashed_password("wrong", self.ORIGINAL_HASH))

    def test_hash_and_verify_roundtrip(self):
        stored = hash_password("s3cret!", iterations=37)
        self.assertTrue(is_hashed_password(stored))
        salt_b64, iterations, _ = stored.split(":")
        self.assertEqual(iterations, "37")
        self.assertEqual(len(salt_b64), 44)
        self.assertTrue(verify_password("s3cret!", stored))
        self.assertFalse(verify_password("S3cret!", stored))

    def test_generate_salt_is_random_and_alphanumeric(self):
        first = generate_salt()
        second = generate_salt()
        self.assertEqual(len(first), 32)
        self.assertNotEqual(first, second)
        self.assertTrue(first.isalnum())

    def test_supports_unicode_and_empty_passwords(self):
        for password in ("", "pässwörd-日本語-пароль", "pässwörd"):
            stored = hash_password(password)
            self.assertTrue(verify_hashed_password(password, stored))
            self.assertFalse(verify_hashed_password(password + "x", stored))

    def test_rejects_invalid_inputs(self):
        with self.assertRaises(ValueError):
            hash_password("x", iterations=0)
        with self.assertRaises(ValueError):
            hash_password("x", salt="")
        with self.assertRaises(TypeError):
            hash_password(b"bytes")
        self.assertFalse(is_hashed_password("plain"))
        self.assertFalse(is_hashed_password("!!!:100:AAAA"))
        self.assertFalse(is_hashed_password("c2FsdA==:0:AAAA"))
        self.assertFalse(verify_hashed_password("x", "not-a-hash"))

    def test_plain_fallback_in_verify_password(self):
        self.assertTrue(verify_password("plain-secret", "plain-secret"))
        self.assertFalse(verify_password("wrong", "plain-secret"))

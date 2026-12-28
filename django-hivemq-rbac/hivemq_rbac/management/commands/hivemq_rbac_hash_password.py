from __future__ import annotations

import getpass

from django.core.management.base import BaseCommand, CommandError

from hivemq_rbac.passwords import (
    DEFAULT_ITERATIONS,
    get_default_iterations,
    hash_password,
)


class Command(BaseCommand):
    help = "Generate a password hash compatible with the HiveMQ RBAC extension."

    def add_arguments(self, parser):
        parser.add_argument(
            "password",
            nargs="?",
            help="Plain password. If omitted, it is read interactively.",
        )
        parser.add_argument("--salt", help="Optional custom salt (default: random).")
        parser.add_argument(
            "--iterations",
            type=int,
            default=None,
            help=f"Hashing iterations (default: {DEFAULT_ITERATIONS} or HIVEMQ_RBAC_PASSWORD_ITERATIONS).",
        )
        parser.add_argument(
            "-q",
            "--quiet",
            action="store_true",
            help="Print only the stored hash value.",
        )

    def handle(self, *args, **options):
        password = options["password"]
        if password is None:
            password = getpass.getpass("Password: ")
        if not password:
            raise CommandError("Password must not be empty.")
        iterations = options["iterations"]
        if iterations is None:
            iterations = get_default_iterations()
        if iterations < 1:
            raise CommandError("Iterations must be larger than 0.")
        stored = hash_password(password, salt=options["salt"], iterations=iterations)
        if not options["quiet"]:
            self.stdout.write("Store the following value in the RBAC user password field:")
            self.stdout.write("-" * 76)
        self.stdout.write(stored)

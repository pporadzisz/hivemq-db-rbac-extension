from django.core.exceptions import ValidationError
from django.test import TestCase

from hivemq_rbac.models import Permission, RbacUser, Role, UserRole
from hivemq_rbac.passwords import verify_hashed_password


class ModelTests(TestCase):
    def test_table_names_match_extension_queries(self):
        self.assertEqual(RbacUser._meta.db_table, "hivemq_rbac_user")
        self.assertEqual(Role._meta.db_table, "hivemq_rbac_role")
        self.assertEqual(Permission._meta.db_table, "hivemq_rbac_permission")
        self.assertEqual(UserRole._meta.db_table, "hivemq_rbac_user_role")

    def test_set_and_check_password(self):
        user = RbacUser(username="alice")
        user.set_password("pass1", iterations=100)
        self.assertTrue(user.check_password("pass1"))
        self.assertFalse(user.check_password("wrong"))
        self.assertTrue(verify_hashed_password("pass1", user.password))

    def test_roles_and_permission_ordering(self):
        role = Role.objects.create(name="role1")
        Permission.objects.create(role=role, topic="second", position=20)
        Permission.objects.create(role=role, topic="first", position=10)
        Permission.objects.create(role=role, topic="third", position=10)
        self.assertEqual(
            list(role.permissions.values_list("topic", flat=True)),
            ["first", "third", "second"],
        )
        user = RbacUser.objects.create(username="alice", password="x")
        UserRole.objects.create(user=user, role=role)
        self.assertEqual(list(user.roles.all()), [role])

    def test_user_role_is_unique(self):
        role = Role.objects.create(name="role1")
        user = RbacUser.objects.create(username="alice", password="x")
        UserRole.objects.create(user=user, role=role)
        from django.db import IntegrityError, transaction

        with self.assertRaises(IntegrityError):
            with transaction.atomic():
                UserRole.objects.create(user=user, role=role)

    def test_username_rejects_mqtt_wildcards(self):
        for username in ("a#b", "a+b"):
            user = RbacUser(username=username, password="x")
            with self.assertRaises(ValidationError):
                user.full_clean()

    def test_permission_validates_topic_and_shared_group(self):
        role = Role.objects.create(name="role1")
        permission = Permission(role=role, topic="   ")
        with self.assertRaises(ValidationError):
            permission.full_clean()
        permission = Permission(role=role, topic="a/#", shared_group="")
        with self.assertRaises(ValidationError):
            permission.full_clean()
        permission = Permission(role=role, topic="a/#", shared_group="#")
        permission.full_clean()

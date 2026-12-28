from django.db import connection
from django.test import TestCase, skipUnlessDBFeature

from hivemq_rbac.models import Permission, RbacUser, Role, UserRole


@skipUnlessDBFeature("supports_transactions")
class SchemaTests(TestCase):
    def test_expected_tables_and_columns_exist(self):
        expected = {
            "hivemq_rbac_user": {
                "id",
                "username",
                "password",
                "is_active",
                "description",
                "created_at",
                "updated_at",
            },
            "hivemq_rbac_role": {"id", "name", "description", "created_at", "updated_at"},
            "hivemq_rbac_permission": {
                "id",
                "role_id",
                "topic",
                "activity",
                "qos",
                "retain",
                "shared_subscription",
                "shared_group",
                "position",
            },
            "hivemq_rbac_user_role": {"id", "user_id", "role_id"},
        }
        with connection.cursor() as cursor:
            tables = set(connection.introspection.table_names(cursor))
            for table, columns in expected.items():
                self.assertIn(table, tables)
                description = connection.introspection.get_table_description(cursor, table)
                actual_columns = {column.name for column in description}
                self.assertTrue(columns.issubset(actual_columns), (table, actual_columns))

    def test_crud_roundtrip(self):
        role = Role.objects.create(name="role1")
        Permission.objects.create(
            role=role,
            topic="data/${{clientid}}/#",
            activity=Permission.Activity.ALL,
            qos=Permission.Qos.ALL,
            retain=Permission.Retain.ALL,
            shared_subscription=Permission.SharedSubscription.ALL,
            shared_group="#",
            position=0,
        )
        user = RbacUser.objects.create(username="user1", password="x")
        user.set_password("pass1", iterations=100)
        user.save()
        UserRole.objects.create(user=user, role=role)
        self.assertEqual(RbacUser.objects.get(username="user1").roles.get(), role)

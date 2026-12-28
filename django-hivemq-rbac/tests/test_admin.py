from django.contrib import admin
from django.contrib.auth import get_user_model
from django.test import TestCase
from django.urls import reverse

from hivemq_rbac.forms import RbacUserAdminForm
from hivemq_rbac.models import Permission, RbacUser, Role, UserRole
from hivemq_rbac.passwords import verify_hashed_password


class AdminFormTests(TestCase):
    def test_add_form_generates_hash_from_plain_password(self):
        form = RbacUserAdminForm(
            data={
                "username": "alice",
                "is_active": "on",
                "description": "",
                "password": "",
                "plain_password": "pass1",
            }
        )
        self.assertTrue(form.is_valid(), form.errors)
        user = form.save()
        self.assertTrue(verify_hashed_password("pass1", user.password))
        self.assertTrue(user.is_active)

    def test_add_form_accepts_stored_password(self):
        form = RbacUserAdminForm(
            data={
                "username": "alice",
                "is_active": "on",
                "description": "",
                "password": "plain-secret",
                "plain_password": "",
            }
        )
        self.assertTrue(form.is_valid(), form.errors)
        user = form.save()
        self.assertEqual(user.password, "plain-secret")

    def test_add_form_requires_a_password(self):
        form = RbacUserAdminForm(
            data={
                "username": "alice",
                "is_active": "on",
                "description": "",
                "password": "",
                "plain_password": "",
            }
        )
        self.assertFalse(form.is_valid())
        self.assertIn("plain_password", form.errors)

    def test_edit_form_keeps_password_when_left_blank(self):
        user = RbacUser.objects.create(username="alice", password="original")
        form = RbacUserAdminForm(
            data={
                "username": "alice",
                "is_active": "on",
                "description": "updated",
                "password": "",
                "plain_password": "",
            },
            instance=user,
        )
        self.assertTrue(form.is_valid(), form.errors)
        saved = form.save()
        self.assertEqual(saved.password, "original")
        self.assertEqual(saved.description, "updated")

    def test_edit_form_hashes_new_plain_password(self):
        user = RbacUser.objects.create(username="alice", password="original")
        form = RbacUserAdminForm(
            data={
                "username": "alice",
                "is_active": "on",
                "description": "",
                "password": "original",
                "plain_password": "new-secret",
            },
            instance=user,
        )
        self.assertTrue(form.is_valid(), form.errors)
        saved = form.save()
        self.assertTrue(verify_hashed_password("new-secret", saved.password))
        self.assertFalse(verify_hashed_password("original", saved.password))


class AdminSiteTests(TestCase):
    def setUp(self):
        self.admin_user = get_user_model().objects.create_superuser(
            username="root",
            email="root@example.com",
            password="root-password",
        )
        self.client.force_login(self.admin_user)

    def test_models_are_registered(self):
        self.assertIn(RbacUser, admin.site._registry)
        self.assertIn(Role, admin.site._registry)
        self.assertIn(Permission, admin.site._registry)

    def test_changelist_pages_render(self):
        role = Role.objects.create(name="role1")
        Permission.objects.create(role=role, topic="data/#")
        user = RbacUser.objects.create(username="alice", password="x")
        UserRole.objects.create(user=user, role=role)
        for model_name in ("rbacuser", "role", "permission"):
            response = self.client.get(reverse(f"admin:hivemq_rbac_{model_name}_changelist"))
            self.assertEqual(response.status_code, 200, model_name)

    def test_admin_add_user_view(self):
        response = self.client.post(
            reverse("admin:hivemq_rbac_rbacuser_add"),
            data={
                "username": "bob",
                "is_active": "on",
                "description": "",
                "password": "",
                "plain_password": "bob-secret",
                "user_roles-TOTAL_FORMS": "0",
                "user_roles-INITIAL_FORMS": "0",
                "user_roles-MIN_NUM_FORMS": "0",
                "user_roles-MAX_NUM_FORMS": "1000",
            },
        )
        self.assertEqual(response.status_code, 302, getattr(response, "context", None))
        user = RbacUser.objects.get(username="bob")
        self.assertTrue(verify_hashed_password("bob-secret", user.password))

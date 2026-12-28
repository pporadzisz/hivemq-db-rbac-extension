from __future__ import annotations

from django import forms
from django.contrib import admin
from django.db import models
from django.utils.translation import gettext_lazy as _

from .forms import RbacUserAdminForm
from .models import Permission, RbacUser, Role, UserRole


class UserRoleInline(admin.TabularInline):
    model = UserRole
    fk_name = "user"
    extra = 0
    fields = ("role",)
    autocomplete_fields = ("role",)
    verbose_name = _("assigned role")
    verbose_name_plural = _("assigned roles")


class PermissionInline(admin.TabularInline):
    model = Permission
    fk_name = "role"
    extra = 0
    fields = (
        "position",
        "topic",
        "activity",
        "qos",
        "retain",
        "shared_subscription",
        "shared_group",
    )
    ordering = ("position", "id")
    show_change_link = True
    formfield_overrides = {
        models.TextField: {"widget": forms.TextInput(attrs={"size": "90"})},
    }


@admin.register(RbacUser)
class RbacUserAdmin(admin.ModelAdmin):
    form = RbacUserAdminForm
    list_display = ("username", "is_active", "roles_display", "updated_at")
    list_filter = ("is_active", "roles")
    search_fields = ("username", "roles__name")
    inlines = (UserRoleInline,)
    readonly_fields = ("created_at", "updated_at")
    save_on_top = True
    fieldsets = (
        (
            None,
            {
                "fields": ("username", "is_active", "description"),
            },
        ),
        (
            _("Password"),
            {
                "fields": ("password", "plain_password"),
                "description": _(
                    "Use 'New plain password' to generate a stored hash compatible "
                    "with the HiveMQ extension, or edit the stored value directly."
                ),
            },
        ),
        (
            _("Timestamps"),
            {
                "fields": ("created_at", "updated_at"),
                "classes": ("collapse",),
            },
        ),
    )

    def get_queryset(self, request):
        return super().get_queryset(request).prefetch_related("roles")

    @admin.display(description=_("roles"))
    def roles_display(self, obj: RbacUser) -> str:
        return ", ".join(role.name for role in obj.roles.all())


@admin.register(Role)
class RoleAdmin(admin.ModelAdmin):
    list_display = ("name", "permission_count", "user_count", "updated_at")
    search_fields = ("name", "description")
    inlines = (PermissionInline,)
    readonly_fields = ("created_at", "updated_at")
    save_on_top = True
    fieldsets = (
        (None, {"fields": ("name", "description")}),
        (
            _("Timestamps"),
            {
                "fields": ("created_at", "updated_at"),
                "classes": ("collapse",),
            },
        ),
    )

    def get_queryset(self, request):
        return super().get_queryset(request).annotate(
            _permission_count=models.Count("permissions", distinct=True),
            _user_count=models.Count("users", distinct=True),
        )

    @admin.display(description=_("permissions"), ordering="_permission_count")
    def permission_count(self, obj: Role) -> int:
        return obj._permission_count

    @admin.display(description=_("users"), ordering="_user_count")
    def user_count(self, obj: Role) -> int:
        return obj._user_count


@admin.register(Permission)
class PermissionAdmin(admin.ModelAdmin):
    list_display = (
        "topic",
        "role",
        "activity",
        "qos",
        "retain",
        "shared_subscription",
        "shared_group",
        "position",
    )
    list_filter = ("role", "activity", "qos", "retain", "shared_subscription")
    search_fields = ("topic", "role__name", "shared_group")
    list_select_related = ("role",)
    ordering = ("role", "position", "id")
    formfield_overrides = {
        models.TextField: {"widget": forms.TextInput(attrs={"size": "90"})},
    }

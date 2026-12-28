from __future__ import annotations

from typing import Optional

from django.core.exceptions import ValidationError
from django.db import models
from django.utils.translation import gettext_lazy as _

from .passwords import hash_password, verify_password


def validate_mqtt_identifier(value: str) -> None:
    if "#" in value or "+" in value:
        raise ValidationError(
            _("MQTT wildcard characters '#' and '+' are not allowed."),
            code="invalid_mqtt_identifier",
        )


class Role(models.Model):
    name = models.CharField(_("name"), max_length=150, unique=True)
    description = models.TextField(_("description"), blank=True, default="")
    created_at = models.DateTimeField(_("created at"), auto_now_add=True)
    updated_at = models.DateTimeField(_("updated at"), auto_now=True)

    class Meta:
        db_table = "hivemq_rbac_role"
        ordering = ["name"]
        verbose_name = _("RBAC role")
        verbose_name_plural = _("RBAC roles")

    def __str__(self) -> str:
        return self.name


class RbacUser(models.Model):
    username = models.CharField(
        _("username"),
        max_length=255,
        unique=True,
        validators=[validate_mqtt_identifier],
        help_text=_(
            "MQTT username. The characters '#' and '+' are not allowed by the extension."
        ),
    )
    password = models.CharField(
        _("stored password"),
        max_length=512,
        help_text=_(
            "Either a HASHED value produced by the password generator "
            "(base64(salt):iterations:base64(PBKDF2-HMAC-SHA512)) or a PLAIN "
            "password, depending on the extension's password-type setting."
        ),
    )
    is_active = models.BooleanField(_("active"), default=True, db_index=True)
    description = models.TextField(_("description"), blank=True, default="")
    roles = models.ManyToManyField(
        Role,
        through="UserRole",
        related_name="users",
        blank=True,
        verbose_name=_("roles"),
    )
    created_at = models.DateTimeField(_("created at"), auto_now_add=True)
    updated_at = models.DateTimeField(_("updated at"), auto_now=True)

    class Meta:
        db_table = "hivemq_rbac_user"
        ordering = ["username"]
        verbose_name = _("RBAC user")
        verbose_name_plural = _("RBAC users")

    def __str__(self) -> str:
        return self.username

    def set_password(self, raw_password: str, *, iterations: Optional[int] = None) -> None:
        self.password = hash_password(raw_password, iterations=iterations)

    def check_password(self, raw_password: str) -> bool:
        return verify_password(raw_password, self.password)

    def clean(self) -> None:
        super().clean()
        self.username = (self.username or "").strip()
        if not self.username:
            raise ValidationError({"username": _("Username must not be empty.")})
        validate_mqtt_identifier(self.username)


class Permission(models.Model):
    class Activity(models.TextChoices):
        ALL = "ALL", _("All")
        PUBLISH = "PUBLISH", _("Publish")
        SUBSCRIBE = "SUBSCRIBE", _("Subscribe")

    class Qos(models.TextChoices):
        ALL = "ALL", _("All")
        ZERO = "ZERO", _("QoS 0")
        ONE = "ONE", _("QoS 1")
        TWO = "TWO", _("QoS 2")
        ZERO_ONE = "ZERO_ONE", _("QoS 0 and 1")
        ONE_TWO = "ONE_TWO", _("QoS 1 and 2")
        ZERO_TWO = "ZERO_TWO", _("QoS 0 and 2")

    class Retain(models.TextChoices):
        ALL = "ALL", _("All")
        RETAINED = "RETAINED", _("Retained")
        NOT_RETAINED = "NOT_RETAINED", _("Not retained")

    class SharedSubscription(models.TextChoices):
        ALL = "ALL", _("All")
        SHARED = "SHARED", _("Shared")
        NOT_SHARED = "NOT_SHARED", _("Not shared")

    role = models.ForeignKey(
        Role,
        on_delete=models.CASCADE,
        related_name="permissions",
        verbose_name=_("role"),
    )
    topic = models.TextField(
        _("topic filter"),
        help_text=_(
            "MQTT topic filter. Supports wildcards # and +, and the placeholders "
            "${{clientid}} and ${{username}}."
        ),
    )
    activity = models.CharField(
        _("activity"),
        max_length=16,
        choices=Activity.choices,
        default=Activity.ALL,
    )
    qos = models.CharField(
        _("QoS"),
        max_length=16,
        choices=Qos.choices,
        default=Qos.ALL,
    )
    retain = models.CharField(
        _("retain"),
        max_length=16,
        choices=Retain.choices,
        default=Retain.ALL,
    )
    shared_subscription = models.CharField(
        _("shared subscription"),
        max_length=16,
        choices=SharedSubscription.choices,
        default=SharedSubscription.ALL,
    )
    shared_group = models.CharField(
        _("shared group"),
        max_length=255,
        default="#",
        help_text=_("Shared subscription group name; '#' matches every group."),
    )
    position = models.PositiveIntegerField(
        _("position"),
        default=0,
        help_text=_("Permissions are evaluated in ascending position order."),
    )

    class Meta:
        db_table = "hivemq_rbac_permission"
        ordering = ["position", "id"]
        verbose_name = _("RBAC permission")
        verbose_name_plural = _("RBAC permissions")

    def __str__(self) -> str:
        return f"{self.role_id}: {self.topic} ({self.activity})"

    def clean(self) -> None:
        super().clean()
        if not self.topic or not self.topic.strip():
            raise ValidationError({"topic": _("Topic filter must not be empty.")})
        if not self.shared_group:
            raise ValidationError({"shared_group": _("Shared group must not be empty.")})


class UserRole(models.Model):
    user = models.ForeignKey(
        RbacUser,
        on_delete=models.CASCADE,
        related_name="user_roles",
        verbose_name=_("user"),
    )
    role = models.ForeignKey(
        Role,
        on_delete=models.CASCADE,
        related_name="user_roles",
        verbose_name=_("role"),
    )

    class Meta:
        db_table = "hivemq_rbac_user_role"
        ordering = ["id"]
        constraints = [
            models.UniqueConstraint(
                fields=["user", "role"],
                name="uniq_hivemq_rbac_user_role",
            )
        ]
        verbose_name = _("RBAC user role")
        verbose_name_plural = _("RBAC user roles")

    def __str__(self) -> str:
        return f"{self.user_id} -> {self.role_id}"

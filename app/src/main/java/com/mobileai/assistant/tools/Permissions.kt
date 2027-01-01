package com.mobileai.assistant.tools

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** One entry in the Settings → Permissions checklist. */
data class PermissionItem(
    val id: String,
    val titleAr: String,
    val titleEn: String,
    val whyAr: String,
    val whyEn: String,
    val granted: Boolean,
    /** Runtime permissions: pass [androidManifestName]; special ones use a settings intent. */
    val runtime: String? = null,
    val settingsAction: ((Context) -> Intent?)? = null
)

object Permissions {

    fun checklist(ctx: Context): List<PermissionItem> = listOf(
        PermissionItem(
            id = "mic",
            titleAr = "الميكروفون",
            titleEn = "Microphone",
            whyAr = "عشان تسمع كلامك وتفهم الأمر بالصوت.",
            whyEn = "To hear your voice commands.",
            granted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
            runtime = Manifest.permission.RECORD_AUDIO
        ),
        PermissionItem(
            id = "camera",
            titleAr = "الكاميرا",
            titleEn = "Camera",
            whyAr = "للكشاف وفتح الكاميرا. مش بيتم تصوير حاجة من غير طلبك.",
            whyEn = "For the flashlight and opening the camera. Nothing is captured without your request.",
            granted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
            runtime = Manifest.permission.CAMERA
        ),
        PermissionItem(
            id = "phone",
            titleAr = "الهاتف",
            titleEn = "Phone",
            whyAr = "لفتح لوحة الاتصال مع الرقم.",
            whyEn = "To open the dialer with a number.",
            granted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED,
            runtime = Manifest.permission.CALL_PHONE
        ),
        PermissionItem(
            id = "sms",
            titleAr = "الرسائل",
            titleEn = "SMS",
            whyAr = "لفتح مسودة رسالة. الإرسال بيتم بضغطة منك.",
            whyEn = "To open an SMS draft. You press send.",
            granted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED,
            runtime = Manifest.permission.SEND_SMS
        ),
        PermissionItem(
            id = "contacts",
            titleAr = "جهات الاتصال",
            titleEn = "Contacts",
            whyAr = "لتحويل اسم الشخص لرقم عند الاتصال أو رسالة واتساب.",
            whyEn = "To resolve a contact name to a number for calls or WhatsApp.",
            granted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED,
            runtime = Manifest.permission.READ_CONTACTS
        ),
        PermissionItem(
            id = "notif",
            titleAr = "الإشعارات",
            titleEn = "Notifications",
            whyAr = "عشان التنبيهات والتوجيه أثناء المحادثة.",
            whyEn = "For progress and error notifications.",
            granted = if (Build.VERSION.SDK_INT >= 33)
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            else NotificationManagerCompat.from(ctx).areNotificationsEnabled(),
            runtime = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.POST_NOTIFICATIONS else null
        ),
        PermissionItem(
            id = "bt",
            titleAr = "البلوتوث",
            titleEn = "Bluetooth",
            whyAr = "لقراءة حالة البلوتوث وفتح لوحته.",
            whyEn = "To read Bluetooth state and open its panel.",
            granted = if (Build.VERSION.SDK_INT >= 31)
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
            else true,
            runtime = if (Build.VERSION.SDK_INT >= 31) Manifest.permission.BLUETOOTH_CONNECT else null
        ),
        PermissionItem(
            id = "write_settings",
            titleAr = "تعديل إعدادات النظام",
            titleEn = "Modify system settings",
            whyAr = "للتحكم في السطوع والتدوير التلقائي. لازم تتفعل من صفحة نظام.",
            whyEn = "For brightness and auto-rotate. Must be enabled from a system page.",
            granted = Settings.System.canWrite(ctx),
            settingsAction = { c -> Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${c.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        ),
        PermissionItem(
            id = "dnd",
            titleAr = "الوصول لوضع عدم الإزعاج",
            titleEn = "Do Not Disturb access",
            whyAr = "لتشغيل/إيقاف وضع عدم الإزعاج.",
            whyEn = "To turn Do Not Disturb on or off.",
            granted = NotificationManagerCompat.from(ctx).let { nm ->
                if (Build.VERSION.SDK_INT >= 23) (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).isNotificationPolicyAccessGranted
                else true
            },
            settingsAction = { c -> Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        ),
        PermissionItem(
            id = "battery_opt",
            titleAr = "تجاهل تحسين البطارية",
            titleEn = "Ignore battery optimisation",
            whyAr = "عشان التطبيق يفضل شغال في الخلفية للاستماع المستمر (اختياري).",
            whyEn = "So the app keeps the continuous listener alive in the background (optional).",
            granted = ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName),
            settingsAction = { c ->
                @Suppress("BatteryLife")
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${c.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    )
}

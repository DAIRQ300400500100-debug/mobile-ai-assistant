package com.mobileai.assistant.tools

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.app.Activity
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.admin.DevicePolicyManager
import android.app.SearchManager
import android.bluetooth.BluetoothManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import android.view.WindowManager
import androidx.core.content.ContextCompat
import com.mobileai.assistant.util.Arabic
import org.json.JSONObject
import java.util.Locale
import java.util.TimeZone

data class ToolResult(
    val ok: Boolean,
    /** Spoken/written summary for the user. */
    val message: String,
    /** Structured payload that goes back to Claude as tool_result. */
    val data: JSONObject = JSONObject()
) {
    fun toJson(): String = JSONObject()
        .put("ok", ok)
        .put("message", message)
        .put("data", data)
        .toString()
}

/**
 * Executes tool calls on the device. Every handler is guarded so a missing permission
 * produces a clear, spoken explanation plus a deep link instead of a crash.
 */
class DeviceTools(private val ctx: Context) {

    private val audio: AudioManager by lazy { ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    fun requiresRuntimePermission(name: String): String? = when (name) {
        "dial" -> if (Build.VERSION.SDK_INT >= 23) Manifest.permission.CALL_PHONE else null
        "send_sms" -> Manifest.permission.SEND_SMS
        "open_camera" -> Manifest.permission.CAMERA
        "toggle_flashlight" -> Manifest.permission.CAMERA
        else -> null
    }

    fun execute(name: String, input: JSONObject): ToolResult = try {
        when (name) {
            "toggle_wifi" -> toggleWifi(state(input))
            "toggle_bluetooth" -> openPanel("bluetooth", "فتحت لوحة البلوتوث، بدّل من هناك.")
            "toggle_flashlight" -> setFlashlight(state(input))
            "open_panel" -> openPanel(input.optString("key", "all_settings"), null)
            "set_dnd" -> setDnd(state(input))
            "set_auto_rotate" -> setAutoRotate(state(input))
            "set_brightness" -> setBrightness(input.optInt("percent", 50), absolute = true)
            "set_brightness_relative" -> setBrightness(input.optInt("delta", 10), absolute = false)
            "set_volume" -> setVolume(input.optString("stream", "music"), input.optInt("percent", 50), absolute = true)
            "set_volume_relative" -> setVolume("music", input.optInt("delta", 10), absolute = false)
            "media_control" -> media(input.optString("action", "play"))
            "open_settings" -> openSettings(input.optString("key", "main"))
            "open_app" -> openApp(input.optString("name", ""))
            "open_camera" -> openCamera()
            "dial" -> dial(input.optString("number", ""))
            "send_sms" -> sms(input.optString("number", ""), input.optString("message", ""))
            "open_whatsapp_chat" -> whatsapp(input.optString("target", ""), input.optString("message", ""))
            "share_text" -> share(input.optString("text", ""))
            "web_search" -> webSearch(input.optString("query", ""))
            "open_maps" -> maps(input.optString("query", ""), input.optBoolean("navigate", false))
            "open_url" -> openUrl(input.optString("url", ""))
            "set_timer" -> timer(input.optInt("seconds", 60))
            "set_alarm" -> alarm(input.optInt("hour", 7), input.optInt("minute", 0), input.optString("label", ""))
            "get_status" -> status(input.optString("what", "all"))
            "set_dark_theme" -> darkTheme(state(input))
            "set_battery_saver" -> batterySaver()
            "set_airplane" -> openPanel("airplane", "فتحت لوحة الطيران، بدّل من هناك.")
            "lock_screen" -> lockScreen()
            "read_screen" -> readScreen()
            "tap_on_screen" -> tapElement(input.optString("label", ""))
            "type_in_field" -> typeText(input.optString("text", ""))
            "set_ringer_mode" -> setRinger(input.optString("mode", "normal"))
            "set_screen_timeout" -> setScreenTimeout(input.optInt("seconds", 60))
            "set_alarm" -> alarm(input.optInt("hour", 7), input.optInt("minute", 0), input.optString("label", ""))
            "cancel_alarm" -> cancelAlarm()
            "wifi_settings_deep" -> openSettings("wifi")
            "open_browser_tab" -> openUrl(input.optString("url", ""))
            else -> ToolResult(false, "الأداة $name غير معروفة.")
        }
    } catch (e: SecurityException) {
        ToolResult(false, "محتاج صلاحية عشان أعمل كده: ${e.message ?: "صلاحية ناقصة"}")
    } catch (e: Exception) {
        ToolResult(false, "حصلت مشكلة: ${e.message ?: e.javaClass.simpleName}")
    }

    // ------------------------------------------------------------------ state helpers

    private fun state(i: JSONObject) = i.optString("state", "toggle").lowercase(Locale.US)

    private fun start(intent: Intent): Boolean = try {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        false
    }

    // ------------------------------------------------------------------ toggles

    private fun toggleWifi(s: String): ToolResult {
        val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val currentlyOn = wm.isWifiEnabled
        val want = when (s) { "on" -> true; "off" -> false; else -> !currentlyOn }
        if (Build.VERSION.SDK_INT >= 29) {
            // Apps can no longer toggle Wi-Fi silently; open the panel (Android 10+).
            openPanel("wifi", null)
            return ToolResult(true, "أندرويد من الإصدار 10 بيمنع تبديل الواي فاي مباشرة، فتحت لك لوحة الواي فاي — بدّل من هناك.", JSONObject().put("opened_panel", true).put("wifi_enabled", currentlyOn))
        }
        @Suppress("DEPRECATION")
        val ok = wm.setWifiEnabled(want)
        return ToolResult(ok && wm.isWifiEnabled == want,
            if (want) "تم تشغيل الواي فاي." else "تم قفل الواي فاي.",
            JSONObject().put("wifi_enabled", wm.isWifiEnabled))
    }

    private fun setFlashlight(s: String): ToolResult {
        val cam = ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = cam.cameraIdList.firstOrNull {
            cam.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return ToolResult(false, "الجهاز ده مفيش فيه كشاف.")
        val on = when (s) { "on" -> true; "off" -> false; else -> !FlashlightState.isOn }
        try {
            cam.setTorchMode(id, on)
        } catch (e: CameraAccessException) {
            return ToolResult(false, "مقدرتش أتحكم في الكشاف. اتأكد من صلاحية الكاميرا.")
        }
        FlashlightState.isOn = on
        return ToolResult(true, if (on) "الكشاف اتشغل." else "الكشاف اتقفل.", JSONObject().put("flashlight", on))
    }

    private fun setDnd(s: String): ToolResult {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 23 && !nm.isNotificationPolicyAccessGranted) {
            start(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            return ToolResult(false, "محتاج صلاحية عدم الإزعاج، فتحتلك صفحة إعداداتها — فعّلها لدعم التطبيق وبعدين جرّب تاني.")
        }
        val want = when (s) { "on" -> true; "off" -> false; else -> nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL }
        nm.setInterruptionFilter(
            if (want) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL
        )
        return ToolResult(true, if (want) "وضع عدم الإزعاج اتشغل." else "وضع عدم الإزعاج اتقفل.", JSONObject().put("dnd", want))
    }

    private fun setAutoRotate(s: String): ToolResult {
        if (!Settings.System.canWrite(ctx)) {
            start(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}")))
            return ToolResult(false, "محتاج صلاحية \"تعديل إعدادات النظام\" للتدوير، فتحتلك الصفحة — فعّلها للتطبيق.")
        }
        val want = when (s) { "on" -> true; "off" -> false; else -> Settings.System.getInt(ctx.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 1) == 0 }
        Settings.System.putInt(ctx.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (want) 1 else 0)
        return ToolResult(true, if (want) "التدوير التلقائي اتشغل." else "التدوير التلقائي اتقفل.", JSONObject().put("auto_rotate", want))
    }

    private fun setBrightness(v: Int, absolute: Boolean): ToolResult {
        if (!Settings.System.canWrite(ctx)) {
            start(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}")))
            return ToolResult(false, "محتاج صلاحية \"تعديل إعدادات النظام\" للسطوع، فتحتلك الصفحة — فعّلها للتطبيق.")
        }
        val current = brightnessPercent()
        val target = when {
            absolute && v >= 1000 -> 100
            absolute && v <= -1000 -> 1
            absolute -> v
            v >= 1000 -> 100
            v <= -1000 -> 1
            else -> current + v
        }.coerceIn(1, 100)
        Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, target * 255 / 100)
        return ToolResult(true, "السطوع بقى $target%.", JSONObject().put("brightness", target))
    }

    private fun setVolume(streamName: String, value: Int, absolute: Boolean): ToolResult {
        val stream = when (streamName) {
            "ring" -> AudioManager.STREAM_RING
            "alarm" -> AudioManager.STREAM_ALARM
            "notification" -> AudioManager.STREAM_NOTIFICATION
            "call" -> AudioManager.STREAM_VOICE_CALL
            else -> AudioManager.STREAM_MUSIC
        }
        val max = audio.getStreamMaxVolume(stream)
        return setVolumeInternal(stream, max, value, absolute, streamName)
    }

    @Suppress("UNUSED_VARIABLE")
    private fun setVolumeInternal(stream: Int, max: Int, value: Int, absolute: Boolean, name: String): ToolResult {
        val current = audio.getStreamVolume(stream)
        val index = when {
            absolute && value <= -1000 -> 0
            absolute && value >= 1000 -> max
            absolute -> (value.coerceIn(0, 100) * max / 100)
            value <= -1000 -> 0
            value >= 1000 -> max
            else -> current + (value * max / 100)
        }.coerceIn(0, max)
        audio.setStreamVolume(stream, index, AudioManager.FLAG_SHOW_UI)
        val pct = if (max == 0) 0 else index * 100 / max
        return ToolResult(true, "الصوت بقى $pct%.", JSONObject().put("volume", pct).put("stream", name))
    }

    private fun media(action: String): ToolResult {
        val key = when (action) {
            "next" -> android.view.KeyEvent.KEYCODE_MEDIA_NEXT
            "previous" -> android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "pause" -> android.view.KeyEvent.KEYCODE_MEDIA_PAUSE
            else -> android.view.KeyEvent.KEYCODE_MEDIA_PLAY
        }
        val ok = runCatching { audio.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, key)); audio.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, key)) }.isSuccess
        val label = when (action) { "next" -> "التالي"; "previous" -> "السابق"; "pause" -> "إيقاف مؤقت"; else -> "تشغيل" }
        return ToolResult(ok, "أرسلت أمر $label للميديا.", JSONObject().put("action", action))
    }

    private fun darkTheme(s: String): ToolResult {
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                val mode = when (s) { "on" -> "yes"; "off" -> "no"; else -> null }
                val cmd = if (mode != null) "cmd uimode night $mode" else "cmd uimode night"
                val p = Runtime.getRuntime().exec(arrayOf("sh", "-c", cmd))
                p.waitFor()
                return ToolResult(true, "غيّرت الوضع الليلي.", JSONObject().put("dark_theme", s))
            } catch (_: Exception) {
                // fall through to Settings screen
            }
        }
        openSettings("display")
        return ToolResult(false, "مقدرتش أغيّر الوضع الليلي تلقائيًا، فتحت إعدادات الشاشة.")
    }

    private fun batterySaver(): ToolResult {
        if (Build.VERSION.SDK_INT >= 29) {
            runCatching { Runtime.getRuntime().exec(arrayOf("am", "start", "-a", Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)).waitFor() }
        }
        val ok = start(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)) || start(Intent("android.settings.BATTERY_SAVER_SETTINGS"))
        return ToolResult(ok, if (ok) "فتحت إعدادات توفير الطاقة — بدّل من هناك." else "مقدرتش أفتح إعدادات توفير الطاقة.",
            JSONObject().put("opened_panel", ok))
    }

    private fun lockScreen(): ToolResult {
        // 1) Device admin lockNow() — the most reliable route.
        if (AssistantAdminReceiver.isActive(ctx) && AssistantAdminReceiver.lockNow(ctx)) {
            return ToolResult(true, "تم قفل الشاشة.", JSONObject().put("locked", true).put("method", "device_admin"))
        }
        // 2) Accessibility global LOCK_SCREEN action.
        if (Build.VERSION.SDK_INT >= 28 && ScreenReaderService.instance?.globalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN) == true) {
            return ToolResult(true, "تم قفل الشاشة.", JSONObject().put("locked", true).put("method", "accessibility"))
        }
        // 3) Offer the opt-in that the user has not enabled yet.
        if (!AssistantAdminReceiver.isActive(ctx)) {
            start(Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, AssistantAdminReceiver.component(ctx))
                .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    "المساعد بيستخدم دي لحاجة واحدة بس: قفل الشاشة لما تطلبها. مفيش تتبّع ولا قراءة بيانات."))
            return ToolResult(false, "عشان أقفل الشاشة، لازم تفعّل \"إدارة الجهاز\" للمساعد — فتحتلك الصفحة، اضغط تفعيل.")
        }
        return ToolResult(false, "مقدرتش أقفل الشاشة.")
    }

    private fun readScreen(): ToolResult {
        val svc = ScreenReaderService.instance
            ?: return ToolResult(false, "قراءة الشاشة محتاجة خدمة Accessibility من الإعدادات. افتحها وارجع جرّب.",
                JSONObject().put("needs_accessibility", true))
        val nodes = svc.snapshot()
        val text = nodes.filter { it.text.isNotBlank() }.joinToString("\n") { it.text }
        val actions = nodes.filter { it.clickable && it.text.isNotBlank() }.map { it.text }
        return ToolResult(true,
            if (text.isBlank()) "الشاشة الحالية مفيهاش نص مقروء." else "قرأت الشاشة الحالية (${nodes.size} عنصر).",
            JSONObject().put("visible_text", text.take(4000)).put("clickable", org.json.JSONArray(actions.take(30))))
    }

    private fun tapElement(label: String): ToolResult {
        val svc = ScreenReaderService.instance
            ?: return ToolResult(false, "الضغط على عناصر الشاشة محتاج خدمة Accessibility.")
        val ok = svc.clickByText(label)
        return ToolResult(ok, if (ok) "ضغطت على \"$label\"." else "مش لاقي عنصر اسمه \"$label\" على الشاشة.")
    }

    private fun typeText(text: String): ToolResult {
        val svc = ScreenReaderService.instance
            ?: return ToolResult(false, "كتابة النص في حقل محتاجة خدمة Accessibility.")
        val ok = svc.setTextInFocusedField(text)
        return ToolResult(ok, if (ok) "كتبت النص في الحقل." else "مفيش حقل نص ظاهر.")
    }

    private fun setRinger(mode: String): ToolResult {
        val target = when (mode.lowercase(Locale.US)) {
            "silent" -> AudioManager.RINGER_MODE_SILENT
            "vibrate" -> AudioManager.RINGER_MODE_VIBRATE
            else -> AudioManager.RINGER_MODE_NORMAL
        }
        return try {
            audio.ringerMode = target
            val label = when (target) {
                AudioManager.RINGER_MODE_SILENT -> "صامت"
                AudioManager.RINGER_MODE_VIBRATE -> "اهتزاز"
                else -> "عادي"
            }
            ToolResult(true, "وضع الرنين بقى: $label.", JSONObject().put("ringer", label))
        } catch (e: SecurityException) {
            start(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            ToolResult(false, "محتاج صلاحية عدم الإزعاج لتغيير وضع الرنين — فتحتلك الصفحة.")
        }
    }

    private fun setScreenTimeout(seconds: Int): ToolResult {
        if (!Settings.System.canWrite(ctx)) {
            start(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}")))
            return ToolResult(false, "محتاج صلاحية \"تعديل إعدادات النظام\" لتغيير مهلة الشاشة.")
        }
        val ms = seconds.coerceIn(15, 30 * 60) * 1000
        Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, ms)
        return ToolResult(true, "مهلة الشاشة بقت ${seconds / 60} دقيقة.", JSONObject().put("screen_timeout_s", seconds))
    }

    // ------------------------------------------------------------------ panels & settings

    private fun openPanel(key: String, spoken: String?): ToolResult {
        val k = key.lowercase(Locale.US)
        val intent: Intent = when (k) {
            "wifi", "internet" -> Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
            "bluetooth" -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            "airplane" -> Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)
            "dnd" -> Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            "battery_saver" -> Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)
            "flashlight" -> Intent(Settings.ACTION_SETTINGS)
            "volume", "sound" -> Intent(Settings.Panel.ACTION_VOLUME)
            "nfc" -> Intent(Settings.Panel.ACTION_NFC)
            else -> Intent(Settings.ACTION_SETTINGS)
        }
        if (k == "flashlight") return setFlashlight("toggle")
        // Settings.Panel.* only exists from API 29; older devices fall back to Settings pages.
        val ok = if (Build.VERSION.SDK_INT >= 29 || k !in PANEL_ONLY_KEYS) {
            start(intent) || start(fallbackFor(k))
        } else {
            start(fallbackFor(k))
        }
        if (!ok) return ToolResult(false, "مقدرتش أفتح اللوحة دي على جهازك.")
        val label = when (k) {
            "wifi", "internet" -> "لوحة الإنترنت"
            "bluetooth" -> "إعدادات البلوتوث"
            "airplane" -> "إعدادات وضع الطيران"
            "dnd" -> "إعدادات عدم الإزعاج"
            "battery_saver" -> "إعدادات توفير الطاقة"
            "volume", "sound" -> "لوحة الصوت"
            "nfc" -> "لوحة NFC"
            else -> "الإعدادات"
        }
        return ToolResult(true, spoken ?: "فتحت $label.", JSONObject().put("opened_panel", k))
    }

    /** Settings act/preact that resolves on every API level for the panel keys. */
    private fun fallbackFor(k: String): Intent = when (k) {
        "wifi", "internet" -> Intent(Settings.ACTION_WIFI_SETTINGS)
        "volume", "sound" -> Intent(Settings.ACTION_SOUND_SETTINGS)
        "bluetooth" -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
        "airplane" -> Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)
        "dnd" -> Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
        "battery_saver" -> Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)
        else -> Intent(Settings.ACTION_SETTINGS)
    }

    private fun openSettings(key: String): ToolResult {
        val k = key.lowercase(Locale.US)
        val action = when (k) {
            "wifi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "airplane" -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
            "data" -> Settings.ACTION_DATA_USAGE_SETTINGS
            "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            "sound" -> Settings.ACTION_SOUND_SETTINGS
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            "apps" -> Settings.ACTION_APPLICATION_SETTINGS
            "location" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            "language" -> Settings.ACTION_LOCALE_SETTINGS
            "date" -> Settings.ACTION_DATE_SETTINGS
            "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            "developer" -> Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS
            "nfc" -> Settings.ACTION_NFC_SETTINGS
            "dnd" -> Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS
            "unknown_sources" -> Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES
            "app_info" -> Settings.ACTION_APPLICATION_DETAILS_SETTINGS
            "main" -> Settings.ACTION_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        val intent = if (k == "app_info" || k == "unknown_sources")
            Intent(action, Uri.parse("package:${ctx.packageName}"))
        else Intent(action)
        val ok = start(intent)
        return ToolResult(ok, if (ok) "فتحت إعدادات $k." else "مقدرتش أفتح الإعدادات دي على جهازك.",
            JSONObject().put("settings", k))
    }

    private fun openApp(name: String): ToolResult {
        if (name.isBlank()) return ToolResult(false, "مش عارف أفتح أنهي تطبيق — قولي اسمه.")
        val pm = ctx.packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val matches = mutableListOf<Pair<String, String>>() // label, pkg/activity
        val candidates = pm.queryIntentActivities(main, 0)
        var best: Pair<String, String>? = null
        var bestScore = 0.0
        for (ri in candidates) {
            val label = ri.loadLabel(pm).toString()
            val pkg = ri.activityInfo.packageName
            if (pkg == ctx.packageName) continue
            val score = score(name, label)
            if (score > bestScore) { bestScore = score; best = label to (pkg + "/" + ri.activityInfo.name) }
            if (score > 0.4) matches += label to (pkg + "/" + ri.activityInfo.name)
        }
        // Common aliases: WhatsApp, Instagram, etc. by package.
        if (best == null || bestScore < 0.35) {
            val alias = ALIASES.entries.firstOrNull { Arabic.matches(name, it.key) || Arabic.normalize(name).contains(it.key) }
            if (alias != null) {
                val pkg = alias.value
                val launcher = candidates.firstOrNull { it.activityInfo.packageName == pkg }
                if (launcher != null) {
                    val ok = start(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                        .setComponent(ComponentName(pkg, launcher.activityInfo.name)))
                    return if (ok) ToolResult(true, "فتحت ${launcher.loadLabel(pm)}.", JSONObject().put("app", launcher.loadLabel(pm).toString()))
                    else ToolResult(false, "مقدرتش أفتح ${alias.key}.")
                }
            }
            return ToolResult(false, "مش لاقي تطبيق اسمه \"$name\" متثبت على الجهاز.",
                JSONObject().put("installed", candidates.map { it.loadLabel(pm).toString() }.take(40)))
        }
        val chosen = best ?: return ToolResult(false, "مش لاقي تطبيق اسمه \"$name\".")
        val pkg = chosen.second.substringBefore('/', chosen.second)
        val act = chosen.second.substringAfter('/', "")
        return if (act.isNotBlank()) {
            val ok = start(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(ComponentName(pkg, act)))
            ToolResult(ok, if (ok) "فتحت ${chosen.first}." else "مقدرتش أفتح ${chosen.first}.", JSONObject().put("app", chosen.first))
        } else {
            val ok = start(ctx.packageManager.getLaunchIntentForPackage(pkg) ?: Intent())
            ToolResult(ok, if (ok) "فتحت ${chosen.first}." else "مقدرتش أفتح ${chosen.first}.", JSONObject().put("app", chosen.first))
        }
    }

    private fun score(query: String, label: String): Double {
        val q = Arabic.normalize(query)
        val l = Arabic.normalize(label)
        if (q == l) return 1.0
        if (l.startsWith(q) || q.startsWith(l)) return 0.8
        if (l.contains(q) || q.contains(l)) return 0.7
        val qt = q.split(' ').filter { it.length >= 2 }
        val hits = qt.count { l.contains(it) }
        return if (qt.isEmpty()) 0.0 else (hits.toDouble() / qt.size) * 0.6
    }

    private val ALIASES = mapOf(
        "واتس" to "com.whatsapp",
        "whatsapp" to "com.whatsapp",
        "فيسبوك" to "com.facebook.katana",
        "facebook" to "com.facebook.katana",
        "انستجرام" to "com.instagram.android",
        "instagram" to "com.instagram.android",
        "تليجرام" to "org.telegram.messenger",
        "telegram" to "org.telegram.messenger",
        "يوتيوب" to "com.google.android.youtube",
        "youtube" to "com.google.android.youtube",
        "جيميل" to "com.google.android.gm",
        "gmail" to "com.google.android.gm",
        "خرايط" to "com.google.android.apps.maps",
        "maps" to "com.google.android.apps.maps",
        "كروم" to "com.android.chrome",
        "chrome" to "com.android.chrome",
        "تيك توك" to "com.zhiliaoapp.musically",
        "tiktok" to "com.zhiliaoapp.musically",
        "كاميرا" to "camera",
        "camera" to "camera"
    )

    private fun openCamera(): ToolResult {
        val intents = listOf(
            Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
            Intent("android.media.action.IMAGE_CAPTURE")
        )
        for (i in intents) if (start(i)) return ToolResult(true, "فتحت الكاميرا.")
        return ToolResult(false, "مفيش تطبيق كاميرا متاح.")
    }

    // ------------------------------------------------------------------ phone / messaging

    private fun resolveContact(raw: String): String {
        if (raw.isBlank()) return raw
        if (Regex("^[+0-9\\s\\-]+$").matches(raw)) return raw
        val uri = Uri.withAppendedPath(ContactsContract.CommonDataKinds.Phone.CONTENT_FILTER_URI, Uri.encode(raw))
        runCatching {
            ctx.contentResolver.query(uri, arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER), null, null, null)?.use { c ->
                if (c.moveToFirst()) return c.getString(0).replace(" ", "")
            }
        }
        return raw
    }

    private fun dial(number: String): ToolResult {
        val number2 = resolveContact(number)
        val ok = start(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number2))))
        return ToolResult(ok, if (ok) "فتحت الاتصال بـ $number2." else "مقدرتش أفتح لوحة الاتصال.", JSONObject().put("number", number2))
    }

    private fun sms(number: String, message: String): ToolResult {
        val num = resolveContact(number)
        val uri = if (num.isBlank()) Uri.parse("smsto:") else Uri.parse("smsto:$num")
        val i = Intent(Intent.ACTION_SENDTO, uri).putExtra("sms_body", message)
        val ok = start(i)
        return ToolResult(ok, if (ok) "فتحت مسودة رسالة. اكتب/ابعت من هناك." else "مقدرتش أفتح الرسائل.", JSONObject().put("draft", true))
    }

    private fun whatsapp(target: String, message: String): ToolResult {
        val num = resolveContact(target).filter { it.isDigit() || it == '+' }
        return if (num.length >= 6 && num != target) {
            val uri = Uri.parse("https://wa.me/${num.trimStart('+')}?text=${Uri.encode(message)}")
            val ok = start(Intent(Intent.ACTION_VIEW, uri))
            ToolResult(ok, "فتحت واتساب للمحادثة.", JSONObject().put("whatsapp", true))
        } else {
            val ok = start(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/${num.trimStart('+')}?text=${Uri.encode(message)}")))
                || start(ctx.packageManager.getLaunchIntentForPackage("com.whatsapp") ?: Intent(Intent.ACTION_VIEW))
            ToolResult(ok, "فتحت واتساب.", JSONObject().put("whatsapp", true))
        }
    }

    private fun share(text: String): ToolResult {
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        val chooser = Intent.createChooser(i, "شارك عبر")
        return ToolResult(start(chooser), "فتحت قائمة المشاركة.")
    }

    private fun webSearch(query: String): ToolResult {
        if (query.isBlank()) return ToolResult(false, "مش واضح أدور على إيه.")
        val ok = start(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, query))
            || start(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(query))))
        return ToolResult(ok, "بديت البحث عن \"$query\".", JSONObject().put("query", query))
    }

    private fun maps(query: String, navigate: Boolean): ToolResult {
        if (query.isBlank()) return ToolResult(false, "مش واضح المكان.")
        val ok = if (navigate) start(Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(query))))
        else start(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(query))))
            || start(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/" + Uri.encode(query))))
        return ToolResult(ok, if (navigate) "بدأت الملاحة إلى $query." else "فتحت الخرائط على $query.")
    }

    private fun openUrl(url: String): ToolResult {
        val u = if (url.startsWith("http")) url else "https://$url"
        return ToolResult(start(Intent(Intent.ACTION_VIEW, Uri.parse(u))), "فتحت $u.")
    }

    // ------------------------------------------------------------------ clock

    private fun timer(seconds: Int): ToolResult {
        val s = seconds.coerceIn(1, 24 * 3600)
        val i = Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, s).putExtra(AlarmClock.EXTRA_SKIP_UI, false)
        val ok = start(i)
        val mins = s / 60
        val human = if (mins >= 1) "$mins دقيقة" else "$s ثانية"
        return ToolResult(ok, if (ok) "ظبطت مؤقت $human." else "مقدرتش أظبط المؤقت.", JSONObject().put("seconds", s))
    }

    private fun alarm(hour: Int, minute: Int, label: String): ToolResult {
        val i = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
            .putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
            .putExtra(AlarmClock.EXTRA_SKIP_UI, false)
        if (label.isNotBlank()) i.putExtra(AlarmClock.EXTRA_MESSAGE, label)
        val ok = start(i)
        return ToolResult(ok, if (ok) "ظبطت المنبه %02d:%02d.".format(hour, minute) else "مقدرتش أظبط المنبه.")
    }

    private fun cancelAlarm(): ToolResult {
        val ok = start(Intent(AlarmClock.ACTION_DISMISS_ALARM).putExtra(AlarmClock.EXTRA_ALARM_SEARCH_MODE, AlarmClock.ALARM_SEARCH_MODE_NEXT))
        return ToolResult(ok, "ألغيت المنبه القادم.", JSONObject().put("cancelled", ok))
    }

    // ------------------------------------------------------------------ status

    fun status(what: String, full: Boolean = false): ToolResult {
        val battery = batteryInfo()
        val sb = StringBuilder()
        val data = JSONObject()
        val w = what.lowercase(Locale.US)
        fun add(key: String, s: String) {
            if (w == "all" || w == key) sb.append(s).append('\n')
        }
        add("battery", "البطارية: ${battery.first}%${if (battery.second) " (بتشحن)" else ""}")
        data.put("battery", battery.first).put("charging", battery.second)

        if (w == "all" || w == "storage" || full) {
            val st = StatFs(Environment.getDataDirectory().path)
            val freeGb = st.availableBytes / 1e9
            val totalGb = st.totalBytes / 1e9
            add("storage", "المساحة الفاضية: %.1f جيجا من %.1f".format(freeGb, totalGb))
            data.put("free_gb", freeGb).put("total_gb", totalGb)
        }
        if (w == "all" || w == "wifi" || full) {
            val ssid = wifiName()
            add("wifi", if (ssid != null) "الواي فاي متصل بـ $ssid" else "الواي فاي مش متصل")
            data.put("wifi_ssid", ssid ?: JSONObject.NULL)
        }
        if (w == "all" || w == "bluetooth" || full) {
            val bt = bluetoothEnabled()
            add("bluetooth", "البلوتوث ${if (bt == true) "شغال" else if (bt == false) "مقفول" else "غير معروف (صلاحية ناقصة)"}")
            data.put("bluetooth", bt ?: JSONObject.NULL)
        }
        if (w == "all" || w == "dnd" || full) {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val dnd = if (Build.VERSION.SDK_INT >= 23 && nm.isNotificationPolicyAccessGranted)
                nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL else null
            add("dnd", "عدم الإزعاج ${if (dnd == true) "شغال" else if (dnd == false) "مقفول" else "مش معروف (محتاج صلاحية)"}")
            data.put("dnd", dnd ?: JSONObject.NULL)
        }
        if (w == "all" || w == "volume" || full) {
            val pct = if (audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) == 0) 0
            else audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            add("volume", "الصوت: $pct%")
            data.put("volume", pct)
        }
        if (w == "all" || w == "brightness" || full) {
            val b = brightnessPercent()
            add("brightness", "السطوع: $b%")
            data.put("brightness", b)
        }
        if (w == "all" || w == "flashlight" || full) {
            add("flashlight", "الكشاف ${if (FlashlightState.isOn) "شغال" else "مقفول"}")
            data.put("flashlight", FlashlightState.isOn)
        }
        add("time", "الوقت: %s".format(java.text.SimpleDateFormat("HH:mm", Locale.getDefault()).format(java.util.Date())))
        return ToolResult(true, sb.toString().trim().ifBlank { "مش عارف اقرا الحالة دي." }, data)
    }

    private fun batteryInfo(): Pair<Int, Boolean> {
        val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val charging = runCatching {
            val i = ctx.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val s = i?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            s == BatteryManager.BATTERY_STATUS_CHARGING || s == BatteryManager.BATTERY_STATUS_FULL
        }.getOrDefault(false)
        return level to charging
    }

    private fun brightnessPercent(): Int = runCatching {
        Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS) * 100 / 255
    }.getOrDefault(50).coerceIn(0, 100)

    @Suppress("DEPRECATION")
    private fun wifiName(): String? = runCatching {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return null
        if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return null
        val wifi = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        // SSID is redacted for apps on API 27+; fall back to a generic label.
        val ssid = wifi.connectionInfo?.ssid?.trim('"')
        if (ssid.isNullOrBlank() || ssid == "<unknown ssid>") "شبكة واي فاي" else ssid
    }.getOrNull()

    @Suppress("DEPRECATION")
    private fun bluetoothEnabled(): Boolean? {
        if (Build.VERSION.SDK_INT >= 31 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) return null
        return runCatching {
            (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter?.isEnabled
        }.getOrNull()
    }

    /** One-line device summary embedded in the system prompt so Claude knows the context without a tool call. */
    fun statusSummary(): String {
        val r = status("all")
        val time = java.text.SimpleDateFormat("HH:mm", Locale.getDefault()).format(java.util.Date())
        val tz = TimeZone.getDefault().id
        return "${r.message}\nlocale=${Locale.getDefault().toLanguageTag()}, timezone=$tz, android=${Build.VERSION.RELEASE}, model=${Build.MODEL}"
    }

    companion object {
        private val PANEL_ONLY_KEYS = setOf("wifi", "internet", "volume", "sound", "nfc")
        /** Keeps the last known flashlight state across calls. */
        object FlashlightState { var isOn = false }
    }
}

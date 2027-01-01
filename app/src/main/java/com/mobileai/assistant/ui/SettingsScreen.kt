package com.mobileai.assistant.ui

import android.app.admin.DevicePolicyManager
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.mobileai.assistant.UiState
import com.mobileai.assistant.data.Prefs
import com.mobileai.assistant.tools.AssistantAdminReceiver
import com.mobileai.assistant.tools.ScreenReaderService
import androidx.compose.material3.ExperimentalMaterial3Api
import com.mobileai.assistant.tools.PermissionItem
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: UiState,
    onBack: () -> Unit,
    onSaveKey: (String) -> Unit,
    onLanguage: (String) -> Unit,
    onVoice: (Boolean) -> Unit,
    onContinuous: (Boolean) -> Unit,
    onWakeWord: (Boolean) -> Unit,
    onModel: (String) -> Unit,
    onRefresh: () -> Unit
) {
    val ar = state.language == "ar"
    val ctx = LocalContext.current
    var key by remember(state.hasApiKey) { mutableStateOf("") }
    var showA11yDialog by remember { mutableStateOf(false) }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onRefresh() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (ar) "الإعدادات" else "Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = if (ar) "رجوع" else "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { pad ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SectionTitle(if (ar) "مفتاح Claude" else "Claude API key", ar)
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Lock, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (ar) "الاتصال الحالي: ${if (state.hasApiKey) "المفتاح محفوظ ✓" else "مفيش مفتاح"}"
                            else if (state.hasApiKey) "Key saved ✓" else "No key",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (state.hasApiKey) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                        )
                    }
                    Text(
                        if (ar) "بيتخزن مشفّر على الجهاز. مفيش أي مفتاح جوّه التطبيق ولا على GitHub."
                        else "Stored encrypted on this device. No key ships with the app or the repo.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = key,
                        onValueChange = { key = it },
                        label = { Text(if (ar) "sk-ant-…" else "sk-ant-…") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onSaveKey(key); key = "" }, enabled = key.isNotBlank()) {
                            Text(if (ar) "حفظ" else "Save")
                        }
                        if (state.hasApiKey) {
                            OutlinedButton(onClick = { onSaveKey(""); key = "" }) {
                                Text(if (ar) "حذف" else "Remove")
                            }
                        }
                    }
                    Text(
                        if (ar) "تجيب المفتاح من console.anthropic.com → API Keys" else "Get a key at console.anthropic.com → API Keys",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            SectionTitle(if (ar) "الموديل" else "Model", ar)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(Prefs.MODEL_HAIKU to "Haiku", Prefs.MODEL_SONNET to "Sonnet").forEach { (id, label) ->
                    FilterChip(
                        selected = state.model == id,
                        onClick = { onModel(id) },
                        label = { Text(label) }
                    )
                }
            }

            SectionTitle(if (ar) "اللغة" else "Language", ar)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = state.language == "ar", onClick = { onLanguage("ar") }, label = { Text("العربية") })
                FilterChip(selected = state.language == "en", onClick = { onLanguage("en") }, label = { Text("English") })
            }

            SectionTitle(if (ar) "الصوت" else "Voice", ar)
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(8.dp)) {
                    ToggleRow(if (ar) "الرد بالصوت (TTS عربي)" else "Speak replies (Arabic TTS)", state.voiceOutput, onVoice)
                    ToggleRow(if (ar) "الاستماع المستمر" else "Continuous listening", state.continuous, onContinuous,
                        subtitle = if (ar) "بيفضل يسمع بعد كل رد" else "Keeps listening after each reply")
                    ToggleRow(if (ar) "كلمة التنبيه (قريبًا)" else "Wake word (coming soon)", state.wakeWord, onWakeWord,
                        subtitle = if (ar) "متوقفة افتراضيًا — مش مفعّلة في الإصدار ده" else "Off by default — not active in this version")
                }
            }

            SectionTitle(if (ar) "الصلاحيات" else "Permissions", ar)
            PermissionsCard(state.permissions, ar, onRefresh, onOpenA11y = { showA11yDialog = true }, permLauncher = { perm -> permLauncher.launch(perm) })

            SectionTitle(if (ar) "حول" else "About", ar)
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (ar) "المساعد 1.0.0" else "Assistant 1.0.0", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (ar) "كلامك ونصك بيتبعت لمزوّد الذكاء الاصطناعي (Anthropic) عشان يفهم الأمر. مفيش حاجة تانية بتطلع من الجهاز، ومفيش تتبّع ولا إعلانات."
                        else "Your speech is transcribed on-device and only the text goes to the AI provider. Nothing else leaves the device. No tracking, no ads.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com"))) }) {
                        Text(if (ar) "سجل التغييرات" else "Changelog")
                    }
                }
            }
            Spacer(Modifier.height(40.dp))
        }
    }

    if (showA11yDialog) {
        AlertDialog(
            onDismissRequest = { showA11yDialog = false },
            title = { Text(if (ar) "خدمة Accessibility — إفصاح" else "Accessibility service — disclosure") },
            text = {
                Text(
                    if (ar) "لو فعّلت خدمة \"المساعد\" من صفحات Accessibility، هيستخدمها في الحالات دي بس، ولما تطلبها إنت:\n\n• قراءة النص الظاهر على الشاشة الحالية (لما تقول \"اقرأ الشاشة\" أو تطلب حاجة من التطبيق المفتوح).\n• الضغط على عنصر تقوله بالاسم، أو الكتابة في حقل نص.\n• قفل الشاشة.\n\nمبيقرأش كلمات المرور ولا الإشعارات، ومفيش أي تسجيل أو رفع من نفسه. النص المقروء بيتبعت لمزوّد الذكاء الاصطناعي بس لو كانت ده جزء من أمرك.\n\nتقدر تلغيها في أي وقت من نفس الصفحة.\n\nهل تفتح صفحة Accessibility؟"
                    else "If you enable the Assistant service in Accessibility settings, it is used only for the following, and only when you ask:\n\n• Reading the text currently on screen (\"read the screen\", or a request about the open app).\n• Tapping an element you name, or typing into a text field.\n• Locking the screen.\n\nIt never reads passwords or notifications, records nothing, and uploads nothing on its own. Screen text reaches the AI provider only as part of your own command.\n\nYou can turn it off any time.\n\nOpen Accessibility settings?",
                    style = MaterialTheme.typography.bodyLarge
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showA11yDialog = false
                    ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }) { Text(if (ar) "فتح الإعدادات" else "Open settings") }
            },
            dismissButton = { TextButton(onClick = { showA11yDialog = false }) { Text(if (ar) "إلغاء" else "Cancel") } }
        )
    }
}

@Composable
private fun SectionTitle(text: String, ar: Boolean) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp)
    )
}

@Composable
private fun ToggleRow(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    subtitle: String? = null
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun PermissionsCard(
    items: List<PermissionItem>,
    ar: Boolean,
    onRefresh: () -> Unit,
    onOpenA11y: () -> Unit,
    permLauncher: (String) -> Unit
) {
    val ctx = LocalContext.current
    val a11y = ScreenReaderService.isEnabled(ctx)
    val admin = AssistantAdminReceiver.isActive(ctx)
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items.forEach { p ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (p.granted) Icons.Filled.CheckCircle else Icons.Filled.Info,
                        null,
                        modifier = Modifier.size(18.dp),
                        tint = if (p.granted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (ar) p.titleAr else p.titleEn, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            if (ar) p.whyAr else p.whyEn,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!p.granted) {
                        OutlinedButton(onClick = {
                            when {
                                p.runtime != null -> permLauncher(p.runtime)
                                p.settingsAction != null -> {
                                    val i = p.settingsAction.invoke(ctx)
                                    if (i != null) ctx.startActivity(i)
                                }
                            }
                        }) { Text(if (ar) "تمكين" else "Enable") }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (a11y) Icons.Filled.CheckCircle else Icons.Filled.Info, null,
                    modifier = Modifier.size(18.dp),
                    tint = if (a11y) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (ar) "خدمة Accessibility (اختيارية)" else "Accessibility service (optional)", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        if (ar) "متفاعلة بس لما تطلب: قراءة الشاشة، الضغط على عنصر، الكتابة في حقل، أو قفل الشاشة. مفيش تسجيل ولا إرسال من نفسها."
                        else "Active only on request: read the screen, tap an element, type into a field, or lock. Nothing recorded or sent on its own.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!a11y) OutlinedButton(onClick = onOpenA11y) { Text(if (ar) "تفاصيل" else "Details") }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (admin) Icons.Filled.CheckCircle else Icons.Filled.Info, null,
                    modifier = Modifier.size(18.dp),
                    tint = if (admin) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (ar) "إدارة الجهاز (اختيارية)" else "Device admin (optional)", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        if (ar) "صلاحية قفل الشاشة بس. مفيش مسح بيانات ولا كلمة سر ولا كاميرا."
                        else "Force-lock only. No wipe, no password, no camera.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!admin) {
                    OutlinedButton(onClick = {
                        ctx.startActivity(Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, AssistantAdminReceiver.component(ctx))
                            .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                                "المساعد بيستخدم دي لحاجة واحدة: قفل الشاشة."))
                    }) { Text(if (ar) "تمكين" else "Enable") }
                }
            }
            OutlinedButton(onClick = onRefresh, modifier = Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.surface)))) {
                Text(if (ar) "تحديث الحالة" else "Refresh status")
            }
        }
    }
}

package com.mobileai.assistant.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mobileai.assistant.ListeningState
import com.mobileai.assistant.Message
import com.mobileai.assistant.Role
import com.mobileai.assistant.UiState
import com.mobileai.assistant.util.Arabic

@Composable
fun AssistantScreen(
    state: UiState,
    onMic: () -> Unit,
    onSend: (String) -> Unit,
    onSpeakAgain: (String) -> Unit,
    onOpenSettings: () -> Unit
) {
    val ar = state.language == "ar"
    val listState = rememberLazyListState()
    var input by remember { mutableStateOf("") }
    val focus = LocalFocusManager.current

    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) listState.animateScrollToItem(state.messages.lastIndex)
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        // ---------------- header ----------------
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (ar) "المساعد" else "Assistant",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    when {
                        !state.hasApiKey && ar -> "وضع محلي — الأوامر البسيطة فقط"
                        !state.hasApiKey -> "Local mode — simple commands only"
                        ar -> "متصل بـ Claude"
                        else -> "Connected to Claude"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (state.hasApiKey) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                )
            }
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Filled.Settings, contentDescription = if (ar) "الإعدادات" else "Settings")
            }
        }

        // ---------------- chat ----------------
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(state.messages, key = { it.id }) { m ->
                MessageBubble(m, ar, onSpeakAgain)
            }
            if (state.partial.isNotBlank()) {
                item { MessageBubble(Message(role = Role.USER, text = state.partial + "…"), ar, onSpeakAgain) }
            }
            if (state.listening == ListeningState.THINKING) {
                item {
                    Text(
                        if (ar) "بفكر…" else "Thinking…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }
        }

        // ---------------- quick chips ----------------
        if (state.messages.size <= 1) {
            val chips = if (ar) listOf("شغّل الكشاف", "البطارية كام؟", "الصوت 30", "افتح واتساب", "مؤقت 5 دقايق")
            else listOf("Flashlight on", "Battery?", "Volume 30", "Open WhatsApp", "Timer 5 min")
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                chips.take(3).forEach { c ->
                    SuggestionChip(onClick = { onSend(c) }, label = { Text(c, maxLines = 1) })
                }
            }
        }

        // ---------------- input + mic ----------------
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text(if (ar) "اكتب أمرك…" else "Type a command…") },
                shape = RoundedCornerShape(24.dp),
                maxLines = 3,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = {
                    if (input.isNotBlank()) { onSend(input); input = ""; focus.clearFocus() }
                })
            )
            Spacer(Modifier.width(10.dp))
            FilledIconButton(
                onClick = {
                    if (input.isNotBlank() && state.listening != ListeningState.LISTENING) {
                        onSend(input); input = ""; focus.clearFocus()
                    } else {
                        onMic()
                    }
                },
                modifier = Modifier.size(52.dp),
                shape = RoundedCornerShape(18.dp),
                enabled = state.listening != ListeningState.THINKING
            ) {
                Icon(
                    if (input.isNotBlank()) Icons.Filled.Send else Icons.Filled.Mic,
                    contentDescription = if (ar) "إرسال" else "Send"
                )
            }
        }

        BigMicButton(
            state = state,
            ar = ar,
            onMic = onMic,
            modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp, start = 24.dp, end = 24.dp)
        )
    }
}

@Composable
private fun BigMicButton(state: UiState, ar: Boolean, onMic: () -> Unit, modifier: Modifier = Modifier) {
    val pulse = rememberInfiniteTransition(label = "pulse")
    val scale by pulse.animateFloat(
        initialValue = 1f,
        targetValue = if (state.listening == ListeningState.LISTENING) 1.12f else 1f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "scale"
    )
    val listening = state.listening == ListeningState.LISTENING
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(104.dp)
                .scale(scale)
                .background(
                    brush = Brush.radialGradient(
                        listOf(
                            if (listening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.secondary
                        )
                    ),
                    shape = RoundedCornerShape(52.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            IconButton(onClick = onMic, modifier = Modifier.size(104.dp)) {
                Icon(
                    if (listening) Icons.Filled.GraphicEq else Icons.Filled.Mic,
                    contentDescription = if (ar) "تكلم" else "Talk",
                    modifier = Modifier.size(46.dp),
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            when (state.listening) {
                ListeningState.LISTENING -> if (ar) "بسمعك… اضغط للتوقف" else "Listening… tap to stop"
                ListeningState.THINKING -> if (ar) "بفكر…" else "Thinking…"
                ListeningState.SPEAKING -> if (ar) "برد عليك…" else "Replying…"
                ListeningState.IDLE -> if (ar) "اضغط واتكلم" else "Tap to talk"
            },
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        AnimatedVisibility(state.continuous) {
            Text(
                if (ar) "الاستماع المستمر متفعّل" else "Continuous listening on",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary
            )
        }
    }
}

@Composable
private fun MessageBubble(m: Message, ar: Boolean, onSpeakAgain: (String) -> Unit) {
    val isUser = m.role == Role.USER
    val rtl = Arabic.isArabic(m.text) || ar
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = when {
                isUser -> MaterialTheme.colorScheme.primary
                m.isError -> MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                else -> MaterialTheme.colorScheme.surface
            },
            shape = RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomStart = if (isUser) 20.dp else 6.dp,
                bottomEnd = if (isUser) 6.dp else 20.dp
            ),
            tonalElevation = if (isUser) 0.dp else 2.dp,
            modifier = Modifier.fillMaxWidth(0.88f)
        ) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(
                    m.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    textAlign = if (rtl) TextAlign.Right else TextAlign.Left,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!isUser && !m.isError && m.text.length > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (m.usedLocal) {
                            Text(
                                if (ar) "محلي" else "on-device",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { onSpeakAgain(m.text) }, modifier = Modifier.size(28.dp)) {
                            Icon(
                                Icons.Filled.MicOff,
                                contentDescription = if (ar) "نطق الرد" else "Speak reply",
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

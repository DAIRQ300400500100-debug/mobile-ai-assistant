# المساعد · Mobile AI Assistant

مساعد صوتي عربي (وإنجليزي) يتحكم في إعدادات موبايلك بالأوامر الصوتية أو الكتابة.
A simple Arabic-first Android assistant that controls your phone's settings by voice or text.

[![Release](https://img.shields.io/github/v/release/OWNER/mobile-ai-assistant?label=APK&color=6e8bff)](../../releases/latest)

| | |
|---|---|
| Android | 8.0 (API 26) وأحدث · 8.0+ |
| الحجم | ~17 MB |
| الحزمة | `com.mobileai.assistant` |
| اللغة | العربية (ar-EG) والإنجليزية |
| شبكة | أوامر بسيطة بدون إنترنت؛ الأوامر المعقدة تحتاج مفتاح API |

---

## 📥 التثبيت / Install

### من الموبايل / From your phone

1. افتح صفحة **Releases** في المستودع ← [Releases](../../releases/latest).
   Open the **Releases** page of this repo.
2. نزّل `app-release.apk` (أو `app-debug.apk`).
   Download `app-release.apk`.
3. لو الموبايل رفض التثبيت: **الإعدادات → التطبيقات → المساعد → تثبيت تطبيقات غير معروفة → السماح**.
   If Android blocks it: **Settings → Apps → Assistant → Install unknown apps → Allow**.
4. افتح التطبيق واضغط على الميكروفون ← اسمح بالميكروفون.
   Open the app, tap the mic, allow microphone.

> ⚠️ التطبيق غير موجود على Google Play، فالمتصفح أو أندرويد هيحذّرك — ده طبيعي لأي APK من بره المتجر.

### البناء بنفسك / Build it yourself

```bash
# Needs JDK 17+ and the Android SDK (ANDROID_HOME)
./gradlew assembleDebug          # → app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease        # needs keystore.properties, see below
./gradlew testDebugUnitTest      # 43 unit tests for the Arabic command parser
```

---

## 🔑 إضافة مفتاح Claude / Add your Claude API key

التطبيق **مش بيجي ومعه مفتاح**. بتستخدم مفتاحك إنت.

1. روح على <https://console.anthropic.com/settings/keys> واعمل **Create Key**.
2. في التطبيق: ⚙️ **الإعدادات → مفتاح Claude** ← الصق المفتاح ← **حفظ**.
3. المفتاح بيتخزن **مشفّر** على الجهاز (EncryptedSharedPreferences) ومش بيتسجل ولا بيتحفظ في أي مكان تاني.

بدون مفتاح: الأوامر المحلية (الكشاف، الصوت، البطارية، فتح التطبيقات، المؤقت…) شغّالة عادي — أي حاجة أعقد بتحتاج المفتاح.

---

## 🎙️ استخدمه إزاي / How to use it

اضغط على **زر الميكروفون** واتكلم، أو اكتب في خانة النص. الرد بيتكتب وبيتقال بالعربي.

### أمثلة / Examples

| بالعربي | English | النتيجة |
|---|---|---|
| شغّل الكشاف / اقفل الكشاف | Turn on the flashlight | كشاف فوري (محلي) |
| البطارية كام؟ | Battery status | نسبة الشحن |
| الصوت 30 / علّي الصوت | Volume 30 / louder | مستوى الصوت |
| السطوع 20 | Brightness 20 | سطوع الشاشة |
| موقت 5 دقايق | Timer 5 minutes | مؤقت |
| نبهني الساعة 7 | Alarm at 7 | منبه |
| افتح واتساب | Open WhatsApp | تطبيق بالاسم |
| افتح محادثة واتساب مع أحمد | WhatsApp chat with Ahmed | محادثة |
| اتصل على 01012345678 | Call 01012345678 | لوحة الاتصال |
| ابحث عن أسعار الذهب | Search gold prices | بحث في المتصفح |
| وصلني للقاهرة | Navigate to Cairo | خرائط |
| فاضل مساحة كام؟ | Free storage? | مساحة القرص |
| اقرأ الشاشة | Read the screen | قراءة الشاشة (اختياري) |
| اقفل الشاشة | Lock the screen | قفل (اختياري) |

---

## 🔐 الصلاحيات / Permissions

| الصلاحية | ليه / Why | إلزامية؟ |
|---|---|---|
| الميكروفون | الأوامر الصوتية | لا — ممكن تكتب |
| الكاميرا | الكشاف وفتح الكاميرا | لا — بس للكشاف |
| الهاتف / الرسائل / جهات الاتصال | تعبئة رقم للاتصال أو رسالة | لا |
| الإشعارات | تنبيهات التطبيق | لا |
| البلوتوث (Android 12+) | قراءة حالة البلوتوث | لا |
| **تعديل إعدادات النظام** | السطوع + التدوير التلقائي | لا — بيفتح صفحة نظام |
| **الوصول لعدم الإزعاج** | تشغيل/إيقاف DND | لا |
| تجاهل تحسين البطارية | الاستماع المستمر في الخلفية | لا |
| **خدمة Accessibility** | قراءة الشاشة، الضغط على عنصر، الكتابة في حقل، قفل الشاشة — **عند طلبك فقط**. لا تسجّل ولا تراقب ولا ترسل شيئًا من نفسها | لا |
| **Device Admin** | `lockNow()` لقفل الشاشة فقط — لا مسح بيانات ولا كلمة سر | لا |

كل صلاحية ليها شرح جوه التطبيق، والأزرار بتوديك على صفحة النظام اللي تفتحها.

👉 تفاصيل الخصوصية كاملة في [PRIVACY.md](PRIVACY.md) — **اللي بيطلع من الجهاز: النص + ملخص حالة الجهاز، لمزوّد الذكاء الاصطناعي بس. مفيش أي حاجة تانية.**

---

## 🧠 كيف يشتغل / How it works

```
                         ┌──────────────────────────────┐
   صوت (SpeechRecognizer) │  Voice → text (on-device)    │
   أو كتابة              └──────────────┬───────────────┘
                                        ▼
                        ┌───────────────────────────────┐
                        │  LocalFastPath (offline)      │  "شغّل الكشاف" ✔ فورًا
                        │  Arabic + English intents     │
                        └──────────────┬────────────────┘
                                غير معروف؟
                                        ▼
              ┌──────────────────────────────────────────┐
              │  Claude API (Messages) + tool schemas    │
              │  tool_use → execute on device → result   │  ← الحلقة كاملة على الجهاز
              │  → tool_result → final text reply        │
              └──────────────────┬───────────────────────┘
                                 ▼
                TTS عربي (ar-EG) + نص في الشاشة
```

- **~30 أداة** معرّفة كـ JSON Schema: Wi-Fi، بلوتوث، طيران، كشاف، عدم إزعاج، تدوير، سطوع، صوت،
  ميديا، إعدادات، تطبيقات، كاميرا، اتصال، SMS، واتساب، مشاركة، بحث، خرائط، مؤقت، منبه، حالة،
  وضع الرنين، مهلة الشاشة، قفل، قراءة الشاشة، الضغط، الكتابة.
- **الأدوات بتتنفّذ على الجهاز بس** — الـ API للفهم والتخطيط فقط، مش بيلمس الجهاز أبدًا.
- **حريص على حدود أندرويد:** تطبيقات الطرف الثالث مش مسموح لها تقفل الواي فاي/البلوتوث/الطيران
  بصمت على Android 10+، فالتطبيق بيفتح اللوحة الصح ويقول لك ده صراحةً بدل ما يدّعي نجاح وهمي.

---

## 🛠️ البنية / Project layout

```
app/src/main/java/com/mobileai/assistant/
├── MainActivity.kt              # Compose host, permission gates, RTL
├── MainViewModel.kt             # UI state, voice orchestration
├── ai/
│   ├── ToolSchema.kt            # JSON schemas + system prompt
│   ├── AnthropicClient.kt       # Messages API (no SDK, one POST/turn)
│   └── AssistantEngine.kt       # fast-path → Claude tool loop
├── brain/LocalFastPath.kt       # offline Arabic/English intent parser
├── tools/
│   ├── DeviceTools.kt           # ~30 on-device handlers
│   ├── Permissions.kt           # permission checklist + deep links
│   ├── ScreenReaderService.kt   # optional accessibility (off by default)
│   └── AssistantAdminReceiver.kt# optional device admin: lockNow only
├── voice/Speech.kt              # SpeechRecognizer (ar-EG/en-US) + Arabic TTS
├── util/Arabic.kt               # normalization, digit folding, matching
└── ui/                          # AssistantScreen, SettingsScreen, Theme

app/src/test/                    # 43 JVM unit tests (parser + normalization)
```

**Stack:** Kotlin 2.0 · Jetpack Compose (Material 3) · AGP 8.5 · minSdk 26 / targetSdk 35 · Gradle KTS.

---

## ✍️ تنويه / Signing release builds

ملف `keystore.properties` (و`*.jks`) **مستثنى من الجيت** عمدًا. لعمل نسخة موقّعة:

```properties
# keystore.properties  (never commit)
storeFile=release-keystore.jks
storePassword=…
keyAlias=assistant
keyPassword=…
```

> احفظ المفتاح ده بعيد عن الريبو — كل تحديث لازم يتوقّع بنفس المفتاح.

---

## 🖼️ لقطات الشاشة / Screenshots

| الشاشة الرئيسية | الإعدادات | الصلاحيات |
|---|---|---|
| _screenshots/home.png_ | _screenshots/settings.png_ | _screenshots/permissions.png_ |

_(أضف الصور في `docs/screenshots/` واستبدل المسارات.)_

---

## 📄 الترخيص / License

MIT — استخدمه وعدّله كما تحب. راجع [LICENSE](LICENSE).

بُني بـ Kotlin + Jetpack Compose، ويعتمد على Anthropic Claude API للفهم اللغوي.
Built with Kotlin + Jetpack Compose. Language understanding by Anthropic Claude.

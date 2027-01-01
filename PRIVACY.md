# Privacy Policy / سياسة الخصوصية

**App:** المساعد (Mobile AI Assistant) · **Package:** `com.mobileai.assistant` · **Last updated:** 2027-01-01

---

## العربية

### ما يخرج من جهازك
فقط شيئان، وفقط عندما تقرر أنت:

1. **النص الذي تكتبه أو تقوله** — يُحوَّل إلى نص على الجهاز عبر خدمة التعرّف على الصوت في أندرويد، ثم يُرسل إلى **واجهة Anthropic (Claude API)** لفهم الأمر.
2. **ملخص حالة الجهاز** (نسبة البطارية، السطوع، الصوت، الاتصال، موديل الجهاز والإصدار) — يُرفَق مع طلبك ليكون الجواب مناسبًا.

إذا طلبت قراءة الشاشة صراحةً، يُرسَل **نص الشاشة الحالية فقط** كجزء من أمرك.

### ما لا يخرج أبدًا
- لا إحداثيات، لا جهات اتصال، لا صور، لا ملفات، لا إشعارات، لا سجل مواقع.
- لا تتبّع، لا إعلانات، لا تحليلات، لا أدوات طرف ثالث.
- لا يخرج أي شيء في الخلفية: التطبيق يرسل فقط ردًّا على أمر طلبته أنت.

### مفتاح API
- **مفتاح Claude الخاص بك** يأتي منك أنت (من `console.anthropic.com`).
- يُخزَّن مشفّرًا على الجهاز عبر `EncryptedSharedPreferences` (AES-256-GCM + Android Keystore).
- لا يُسجَّل في أي ملف لوج، ولا يُرسَل لأي مكان غير `api.anthropic.com`.
- لا يوجد أي مفتاح داخل التطبيق نفسه ولا في مستودع GitHub.
- تستطيع حذفه في أي وقت من الإعدادات.

### الخدمات الاختيارية (متوقفة افتراضيًا)
| الخدمة | ما تفعله | ما لا تفعله |
|---|---|---|
| خدمة Accessibility | تقرأ نص الشاشة الحالية، تضغط عنصرًا، تكتب في حقل، تقفل الشاشة — **عند طلبك فقط** | لا تسجّل، لا تراقب، لا تُرسل شيئًا في الخلفية |
| Device Admin | `lockNow()` لقفل الشاشة | لا مسح بيانات، لا كلمة سر، لا كاميرا |
| الاستماع المستمر | تعيد فتح الميكروفون بعد كل رد (اختياري) | لا تسمع إلا والاستماع مفعّل والواجهة مفتوحة |
| كلمة التنبيه | **عنصر نائب فقط، غير مفعّل** | لا شيء |

### حذف بياناتك
مسح التطبيق من الجهاز يمسح المفتاح والإعدادات معه. لا يحتفظ المطور بأي شيء — لا يوجد خادم للتطبيق.

### الطرف الثالث
الطلبات تذهب إلى **Anthropic PBC** وفقًا لشروط استخدامهم: <https://www.anthropic.com/legal/privacy>

---

## English

### What leaves your device
Only two things, and only when you choose to act:

1. **The text you type or say** — transcribed on-device by Android's speech recognizer, then sent to the **Anthropic Claude API** so the command can be understood.
2. **A short device-status summary** (battery, brightness, volume, connectivity, model, OS version) attached to your request so the answer fits your phone.

If you explicitly ask to read the screen, **the current screen text only** is sent as part of that command.

### What never leaves
- No location, contacts, photos, files, notifications or browsing history.
- No tracking, ads, analytics or third-party SDKs.
- Nothing sent in the background — requests happen only in response to a command you issued.

### Your API key
- **You supply your own Claude API key** (from `console.anthropic.com`).
- It is stored encrypted on-device with `EncryptedSharedPreferences` (AES-256-GCM + Android Keystore).
- It is never logged and never sent anywhere except `api.anthropic.com`.
- No key is bundled in the app or stored in this repository.
- You can delete it from Settings at any time.

### Optional services (off by default)
| Service | Does | Never does |
|---|---|---|
| Accessibility service | Reads current screen text, taps an element, types into a field, locks the screen — **only on your request** | Never records, monitors or sends anything on its own |
| Device admin | `lockNow()` to lock the screen | No data wipe, no passwords, no camera |
| Continuous listening | Re-opens the mic after each reply (opt-in) | Never listens unless enabled and the UI is open |
| Wake word | **Placeholder only, not active** | Nothing |

### Deleting your data
Uninstalling the app removes the key and all settings. The developer keeps nothing — there is no app server.

### Third party
Requests go to **Anthropic PBC** under their privacy policy: <https://www.anthropic.com/legal/privacy>

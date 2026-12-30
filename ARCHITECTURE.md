# البنية
MVVM مع فصل الطبقات في وحدة واحدة:
- `domain/` منطق Kotlin خالص: الإجراءات، قواعد الأمان، الأوامر المحلية
- `data/` الإعدادات وRoom
- `gemini/` الخادم وWebSocket
- `voice/` الصوت والجلسة والخدمة الأمامية
- `automation/` خدمة الوصول ومنفّذ الإجراءات
- `capture/` مشاركة الشاشة
- `ui/` Compose وViewModel

المسار: صوت ← Gemini ← functionCall ← تحقق (ActionFactory) ← سياسة (ActionPolicy) ← تأكيد ← تنفيذ ← تحقق من النتيجة ← toolResponse.

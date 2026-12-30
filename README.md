# FLOWDIVE AI (Flowgame77)

مساعد صوتي لأندرويد (Kotlin + Compose) يتحدث عبر Gemini Live ويتحكم في الهاتف بإذنك.

**تنزيل APK:** تبويب Actions ← آخر تشغيل ناجح لـ "Android build" ← Artifacts ← FLOWDIVE-debug-apk.

- [INSTALLATION.md](INSTALLATION.md) التثبيت والبناء
- [API_SETUP.md](API_SETUP.md) مفتاح Gemini والخادم
- [ANDROID_PERMISSIONS.md](ANDROID_PERMISSIONS.md) الأذونات
- [ARCHITECTURE.md](ARCHITECTURE.md) البنية
- [SECURITY.md](SECURITY.md) الأمان

## ما لم يُختبر بعد
الاختبارات الآلية تغطي الأوامر وقواعد الأمان وتحليل رسائل Gemini والخادم فقط.
AccessibilityService وMediaProjection والصوت واتصال Gemini Live تحتاج اختباراً على هاتف حقيقي بمفتاح حقيقي:

- [ ] "اختبار الاتصال" ينجح
- [ ] محادثة صوتية ومقاطعة الرد
- [ ] فصل الشبكة ثم إعادة الاتصال
- [ ] "افتح واتساب"، "انزل تحت"، "ارجع"
- [ ] نافذة التأكيد قبل الكتابة والإرسال
- [ ] مشاركة الشاشة ثم إيقافها
- [ ] رفض إذن الميكروفون

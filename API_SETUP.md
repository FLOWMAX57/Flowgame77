# إعداد Gemini
**الطريقة السهلة:** في التطبيق ← إعدادات المفتاح ← الصق مفتاح AI Studio ← حفظ واختبار. ما تحتاج خادم.

## اختياري: خادم خاص
1. أنشئ مفتاحاً من Google AI Studio (aistudio.google.com). لا تضعه في المستودع أو في التطبيق.
2. اختر `APP_TOKEN`: نص عشوائي من 32 حرفاً أو أكثر (كلمة سر بين التطبيق وخادمك).

## Cloudflare Workers (يمكن من الهاتف)
1. dash.cloudflare.com ← Workers & Pages ← Create ← Worker.
2. Edit code: الصق محتوى `backend/worker.js` ثم Deploy.
3. Settings ← Variables and Secrets: أضف `GEMINI_API_KEY` و`APP_TOKEN` كـ Secret.
4. في التطبيق ← إعدادات الخادم: ضع رابط الـ Worker (https) و`APP_TOKEN` ثم "حفظ واختبار".

## أو أي خادم Node 20+
`cd backend && GEMINI_API_KEY=... APP_TOKEN=... npm start` خلف HTTPS.

## النموذج
الافتراضي `gemini-4-live`. يمكن تغييره من إعدادات الذكاء (مثل `gemini-live-1`). راجع صفحة أسعار Google للحصص والتكلفة.

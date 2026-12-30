# التثبيت
1. من GitHub (سجّل دخولك): Actions ← Android build ← آخر تشغيل ناجح ← FLOWDIVE-debug-apk.
2. فك ضغط الملف وافتح `app-debug.apk` واسمح بالتثبيت من هذا المصدر.
3. كل تشغيل يوقّع APK التجريبي بمفتاح مختلف، فاحذف النسخة القديمة قبل تثبيت الجديدة (تُحذف ذاكرتها، صدّرها أولاً).

## البناء محلياً
JDK 17 وAndroid SDK 35: `./gradlew testDebugUnitTest assembleDebug` أو افتح المجلد في Android Studio.

## إصدار موقّع
أضف GitHub Secrets: `KEYSTORE_BASE64` و`KEYSTORE_PASSWORD` و`KEY_ALIAS` و`KEY_PASSWORD` ثم شغّل "Android release".

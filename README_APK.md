# مشروع HAMZA MAFIA — دليل بناء ملف APK (Capacitor + Android)

هذا الأرشيف يجمع واجهة اللعبة (`www/index.html`) مع مشروع **Capacitor** وإضافة **WifiServerPlugin.java** لتشغيل خادم WebSocket محلي داخل التطبيق دون إنترنت عبر نقطة اتصال Wi-Fi (Hotspot).

## خطوات التحويل إلى APK

1. تأكد من تثبيت **Node.js** و **Android Studio (SDK 34)**.
2. فك ضغط المجلد وافتح الطرفية (Terminal) داخله، ثم نفّذ:
   ```bash
   npm install
   npx cap add android
   npx cap sync android
   ```
   *(ملاحظة: ملفات `MainActivity.java` و `WifiServerPlugin.java` و `AndroidManifest.xml` و `build.gradle` جاهزة داخل مجلد `android/app/`، وعند تنفيذ `npx cap add android` أو المزامنة احتفظ بها).*
3. افتح المشروع في Android Studio:
   ```bash
   npx cap open android
   ```
4. من Android Studio اختر **Build > Build Bundle(s) / APK(s) > Build APK(s)** لتوليد ملف التطبيق وتثبيته على هواتف الأصدقاء (Android 7.0 فأعلى).

## طريقة اللعب عبر نقطة اتصال Wi-Fi
1. يفتح المضيف نقطة الاتصال (Hotspot) من هاتفه، ويتصل بقية اللاعبين بالشبكة.
2. يفتح المضيف التطبيق ويضغط على **غرفة محلية (Wi-Fi Hotspot) > إنشاء غرفة**.
3. يظهر عنوان الخادم المحلي للمضيف (مثل `192.168.43.1:8080`) ورمز الغرفة.
4. يدخل اللاعبون الآخرون العنوان ورمز الغرفة للانضمام والمزامنة اللحظية دون إنترنت.

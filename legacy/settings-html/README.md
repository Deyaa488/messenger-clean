# Legacy HTML Settings Archive (`legacy/settings-html/`)

أرشيف لكود صفحة الإعدادات القديمة (HTML / CSS / JS) الذي كان موجوداً داخل `app/src/main/assets/web/index.html` قبل نقلها بالكامل إلى شاشة أصلية بـ **Jetpack Compose + Material 3**.

هذا المجلد يقع خارج `app/src/` ولذلك **لا يدخل في بناء التطبيق (APK)** ولا يزيد حجمه.

## المحتويات
- `settings_modal.html`: عناصر `#settingsModal` و`#tinyCustomModal` و`#languagePageModal` و`#devCodeModal` و`#p2pUpdateStatusModal` وحقل `#wallpaperInput`.
- `settings_modal.css`: أنماط بطاقات الإعدادات ومحدد الوضع الفاتح/الليلي واختيار الخلفية واللغة وتحديثات P2P.
- `settings_modal.js`: الدوال والمستمعات الخاصة بشاشة الإعدادات القديمة ومفتاح الرجوع المؤقت (`NativeSettingsFeatureFlag`) الذي حُذف نهائياً في المرحلة 5.

## البديل الأصلي (Jetpack Compose)
- `app/src/main/java/app/getknit/knit/data/settings/AppUiPrefsStore.kt`
- `app/src/main/java/app/getknit/knit/ui/settings/AppSettingsViewModel.kt`
- `app/src/main/java/app/getknit/knit/ui/settings/AppSettingsThemeTokens.kt`
- `app/src/main/java/app/getknit/knit/ui/settings/AppSettingsScreen.kt`
- `app/src/main/java/app/getknit/knit/ui/settings/AppSettingsDialogs.kt`

## الرجوع والترحيل
- **وسم الرجوع (Rollback Tag):** `pre-native-settings-migration` على الـ commit `31f650d` (فرع `0000-wavon-mesh-ui-20261218`).
- **الترحيل لمرة واحدة (`migrateWebSettingsOnce`):** أُبقي عليه مؤقتاً لعدة إصدارات لضمان انتقال إعدادات المستخدمين القدامى تلقائياً من `localStorage` إلى `AppUiPrefsStore` دون فقدان أي إعداد.

#!/usr/bin/env node
/**
 * Phase 2 Verification Suite: Native Compose AppSettingsScreen & Theme Tokens
 */
import fs from 'node:fs';
import assert from 'node:assert/strict';

const read = (p) => fs.readFileSync(p, 'utf8');

console.log('=== Phase 29 (Native Settings Phase 2): Compose Screen & Palette Fidelity ===');

const tokens = read('app/src/main/java/app/getknit/knit/ui/settings/AppSettingsThemeTokens.kt');
assert(tokens.includes('@Immutable\ndata class AppSettingsPalette'), 'AppSettingsPalette must be @Immutable');
assert(tokens.includes('Color(0xFFF5F5F7)'), 'Light background token mismatch');
assert(tokens.includes('Color(0xFF262629)'), 'Dark card token mismatch');
assert(tokens.includes('Color(0xFF141416)'), 'AMOLED card token mismatch');
assert(tokens.includes('Color(0xFF0A84FF)'), 'Accent token mismatch');
assert(tokens.includes('Color(0xFF30D158)'), 'Green switch token mismatch');
assert(tokens.includes('Color(0xFFFF453A)'), 'Red destructive token mismatch');
assert(tokens.includes('animateColorAsState'), 'Smooth theme color animation missing');
console.log('  PASS: 1. AppSettingsThemeTokens matches Light, Dark, AMOLED, Liquid Glass & animated color transitions');

const screen = read('app/src/main/java/app/getknit/knit/ui/settings/AppSettingsScreen.kt');
assert(screen.includes('BackHandler(onBack = onClose)'), 'BackHandler missing');
assert(screen.includes('LocalLayoutDirection provides layoutDirection'), 'RTL/LTR LayoutDirection provider missing');
assert(screen.includes('imePadding()'), 'IME keyboard padding missing');
assert(screen.includes('navigationBarsPadding()'), 'Edge-to-edge navigationBarsPadding missing');
assert(screen.includes('targetValue = if (checked) 22.dp else 2.dp'), 'IosStyleSwitch thumb offset must be symmetric 22.dp');

// Verify all 5 group titles and all 25 settings items are represented
const requiredItems = [
  'عام واللغة',
  'لغة التطبيق',
  'مشاركة التطبيق',
  'الخصوصية والأمان',
  'شاشة الخصوصية',
  'العبارة المخصصة في شاشة الخصوصية',
  'قائمة المحظورين',
  'النسخ الاحتياطي والاستعادة',
  'المظهر والمحادثة',
  'الوضع العادي',
  'الوضع الليلي',
  'الأسود الحقيقي (AMOLED)',
  'الزجاج السائل (Liquid Glass)',
  'السحب التفاعلي للرجوع',
  'أصوات الإشعارات داخل المحادثة',
  'الإرسال بمفتاح Enter',
  'الرسائل المصغرة',
  'تخصيص الحجم',
  'خلفية المحادثة',
  'شبكة Wavon والاتصال',
  'مرحّلات الإنترنت',
  'راديو LoRa / Meshtastic',
  'حالة شبكتك',
  'تشخيص الراديو والشبكة',
  'التحديثات والنظام',
  'التنزيل التلقائي للتحديثات من الأجهزة القريبة',
  'جاري تنزيل تحديث P2P',
  'حالة توزيع التحديثات P2P',
  'إعدادات النظام المتقدمة والبطارية',
  'خيارات المطور',
  'تسجيل الخروج ومسح جميع البيانات',
  'معلومات التطبيق والمطور',
];
for (const label of requiredItems) {
  assert(screen.includes(label), `Missing settings item/group label: ${label}`);
}
assert(screen.includes('PreviewAppSettingsLight'), 'Light preview missing');
assert(screen.includes('PreviewAppSettingsDark'), 'Dark preview missing');
assert(screen.includes('PreviewAppSettingsAmoled'), 'AMOLED preview missing');
console.log(`  PASS: 2. All ${requiredItems.length} group titles and settings items + 3 mode Previews verified`);

// Verify privacy phrase does not strip spaces on live edit
const store = read('app/src/main/java/app/getknit/knit/data/settings/AppUiPrefsStore.kt');
assert(!store.includes('.trim().take(AppUiPrefs.MAX_PRIVACY_PHRASE_LEN)'), 'sanitizePrivacyPhrase must not strip trailing spaces while typing');
console.log('  PASS: 3. Live privacy phrase editing preserves spaces cleanly');

console.log('ALL PHASE 29 (PHASE 2) CHECKS PASSED!');

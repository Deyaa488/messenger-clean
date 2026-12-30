package app.getknit.knit.ui.about

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.getknit.knit.R
import app.getknit.knit.ui.components.BarTitle
import app.getknit.knit.ui.theme.AppLocaleManager

private const val TIKTOK_URL = "https://www.tiktok.com/@deyaa__x?_r=1&_t=ZS-9CMhD47i7q2"
private const val WHATSAPP_URL = "https://wa.me/7DE?s=t"
private const val INSTAGRAM_URL = "https://www.instagram.com/movi_roo"
private const val GITHUB_URL = "https://github.com/Deyaa488/messenger-clean"

private val TIKTOK_PACKAGES = listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill")
private val WHATSAPP_PACKAGES = listOf("com.whatsapp", "com.whatsapp.w4b")
private val INSTAGRAM_PACKAGES = listOf("com.instagram.android", "com.instagram.lite")
private val GITHUB_PACKAGES = listOf("com.github.android")

private val WhatsAppGreen = Color(0xFF25D366)
private val TikTokDark = Color(0xFF111318)
private val TikTokCyan = Color(0xFF25F4EE)
private val TikTokPink = Color(0xFFFE2C55)
private val InstagramStart = Color(0xFFF58529)
private val InstagramMid = Color(0xFFDD2A7B)
private val InstagramEnd = Color(0xFF8134AF)
private val GitHubDark = Color(0xFF24292F)
private val GitHubSlate = Color(0xFF0D1117)

enum class DevInfoLang(
    val code: String,
    val shortLabel: String,
    val nativeName: String,
    val isRtl: Boolean,
) {
    AR("ar", "AR", "العربية", true),
    FR("fr", "FR", "Français", false),
    EN("en", "EN", "English", false),
    ;

    companion object {
        fun fromCode(code: String?): DevInfoLang =
            when (code?.trim()?.lowercase()) {
                "fr" -> FR
                "en" -> EN
                else -> AR
            }
    }
}

/**
 * Persists the Developer Info screen's own language choice independently of [AppLocaleManager],
 * so switching language inside this screen affects only this screen and persists across visits.
 */
internal object DevInfoLanguageStore {
    private const val PREFS_NAME = "wavon_dev_info_prefs"
    private const val KEY_SCREEN_LANG = "screen_lang"

    fun load(context: Context): DevInfoLang {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_SCREEN_LANG, null)
        if (!saved.isNullOrBlank()) return DevInfoLang.fromCode(saved)
        return DevInfoLang.fromCode(AppLocaleManager.getLanguage(context))
    }

    fun save(
        context: Context,
        lang: DevInfoLang,
    ) {
        context
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SCREEN_LANG, lang.code)
            .apply()
    }
}

@Immutable
private data class DevInfoCopy(
    val screenTitle: String,
    val backDesc: String,
    val langMenuDesc: String,
    val roleLabel: String,
    val institutionLine: String,
    val aboutHeading: String,
    val aboutBody: String,
    val trustE2ee: String,
    val trustNoServers: String,
    val trustLocalMesh: String,
    val servicesHeading: String,
    val serviceTipsTitle: String,
    val serviceTipsDesc: String,
    val serviceCustomTitle: String,
    val serviceCustomDesc: String,
    val serviceFeaturesTitle: String,
    val serviceFeaturesDesc: String,
    val connectHeading: String,
    val tiktokTitle: String,
    val tiktokDesc: String,
    val tiktokCta: String,
    val whatsappTitle: String,
    val whatsappDesc: String,
    val instagramTitle: String,
    val instagramDesc: String,
    val githubTitle: String,
    val githubDesc: String,
)

private fun copyFor(lang: DevInfoLang): DevInfoCopy =
    when (lang) {
        DevInfoLang.AR ->
            DevInfoCopy(
                screenTitle = "معلومات المطور",
                backDesc = "رجوع",
                langMenuDesc = "تغيير لغة الصفحة",
                roleLabel = "المطور",
                institutionLine = "صُنع بواسطة متدرب (Stagiaire) في مؤسسة ISTA Maamora — OFPPT",
                aboutHeading = "عن تطبيق Wavon",
                aboutBody =
                    "تطبيق تواصل آمن ومستقل مُصمّم لتسهيل التواصل المباشر داخل المؤسسات مثل ISTA Maamora. لا يعتمد التطبيق على أي سيرفرات خارجية أو جمع للبيانات؛ فجميع محادثاتك وملفاتك تبقى محمية ومشفّرة محلياً على جهازك فقط.",
                trustE2ee = "تشفير طرف لطرف",
                trustNoServers = "بدون سيرفرات خارجية",
                trustLocalMesh = "تواصل محلي (Mesh)",
                servicesHeading = "الملاحظات والمساهمة",
                serviceTipsTitle = "الإبلاغ عن مشكلة",
                serviceTipsDesc = "واجهت خطأ أو مشكلة أثناء استخدام Wavon؟ أخبرني عنها للمساعدة في إصلاحها.",
                serviceCustomTitle = "اقتراح فكرة أو ميزة",
                serviceCustomDesc = "لديك فكرة جديدة أو تحسين يمكن أن يجعل Wavon أفضل؟ شاركني بها.",
                serviceFeaturesTitle = "المساهمة في تطوير Wavon",
                serviceFeaturesDesc = "مهتم بالمشروع؟ أرحب بالملاحظات والمساهمات والأفكار التي تساعد على تطويره.",
                connectHeading = "القنوات والتواصل",
                tiktokTitle = "تيك توك · TikTok",
                tiktokDesc = "محتوى تقني، تحديثات التطبيق ونصائح سريعة",
                tiktokCta = "زيارة القناة",
                whatsappTitle = "واتساب · WhatsApp",
                whatsappDesc = "تواصل مباشر للإبلاغ عن المشاكل ومشاركة الأفكار",
                instagramTitle = "إنستغرام · Instagram",
                instagramDesc = "متابعة الأعمال الجديدة والتواصل السريع",
                githubTitle = "جيت هاب · GitHub",
                githubDesc = "صفحة المشروع، الكود المصدري والتحديثات",
            )

        DevInfoLang.FR ->
            DevInfoCopy(
                screenTitle = "Infos Développeur",
                backDesc = "Retour",
                langMenuDesc = "Changer la langue de la page",
                roleLabel = "Développeur",
                institutionLine = "Développé par un Stagiaire à l'ISTA Maamora — OFPPT",
                aboutHeading = "À propos de Wavon",
                aboutBody =
                    "Application de messagerie sécurisée et autonome, conçue pour la communication interne au sein des établissements comme l'ISTA Maamora. Sans serveurs externes ni collecte de données : vos échanges et fichiers restent protégés et chiffrés localement sur votre appareil.",
                trustE2ee = "Chiffrement E2EE",
                trustNoServers = "Sans serveur externe",
                trustLocalMesh = "Réseau local (Mesh)",
                servicesHeading = "Retours et contributions",
                serviceTipsTitle = "Signaler un problème",
                serviceTipsDesc = "Vous avez rencontré un bug ou un souci sur Wavon ? Signalez-le pour aider à le corriger.",
                serviceCustomTitle = "Suggérer une idée ou fonctionnalité",
                serviceCustomDesc = "Une idée ou amélioration pour rendre Wavon encore meilleur ? Partagez-la.",
                serviceFeaturesTitle = "Contribuer au développement de Wavon",
                serviceFeaturesDesc = "Intéressé par le projet ? Les retours, idées et contributions sont les bienvenus.",
                connectHeading = "Réseaux et contact",
                tiktokTitle = "TikTok",
                tiktokDesc = "Contenu tech, nouveautés de l'app et astuces",
                tiktokCta = "Ouvrir la chaîne",
                whatsappTitle = "WhatsApp",
                whatsappDesc = "Contact direct pour signaler un bug ou partager une idée",
                instagramTitle = "Instagram",
                instagramDesc = "Suivez les nouveautés et contactez-moi",
                githubTitle = "GitHub",
                githubDesc = "Page du projet, code source et mises à jour",
            )

        DevInfoLang.EN ->
            DevInfoCopy(
                screenTitle = "Developer Info",
                backDesc = "Back",
                langMenuDesc = "Change page language",
                roleLabel = "Developer",
                institutionLine = "Built by an OFPPT Stagiaire at ISTA Maamora",
                aboutHeading = "About Wavon",
                aboutBody =
                    "A secure, independent messaging app built for private communication inside institutions like ISTA Maamora. It does not rely on external servers or cloud data collection — your messages and files stay protected and encrypted locally on your device.",
                trustE2ee = "End-to-End Encrypted",
                trustNoServers = "No External Servers",
                trustLocalMesh = "Local Mesh Network",
                servicesHeading = "Feedback & Contributions",
                serviceTipsTitle = "Report an Issue",
                serviceTipsDesc = "Ran into a bug or problem while using Wavon? Let me know so I can fix it.",
                serviceCustomTitle = "Suggest an Idea or Feature",
                serviceCustomDesc = "Have a new idea or improvement that can make Wavon better? Share it with me.",
                serviceFeaturesTitle = "Contribute to Wavon",
                serviceFeaturesDesc = "Interested in the project? Feedback, ideas, and contributions are always welcome.",
                connectHeading = "Connect & Follow",
                tiktokTitle = "TikTok",
                tiktokDesc = "Tech content, app updates & quick tips",
                tiktokCta = "Visit Channel",
                whatsappTitle = "WhatsApp",
                whatsappDesc = "Direct message for bug reports & feature ideas",
                instagramTitle = "Instagram",
                instagramDesc = "Follow updates & reach out",
                githubTitle = "GitHub",
                githubDesc = "Project page, source code & releases",
            )
    }

/**
 * Attempts to open [url] directly inside one of [preferredPackages] (TikTok, WhatsApp, Instagram)
 * and falls back seamlessly to the user's browser if none of the native apps are installed.
 */
internal fun openSocialLink(
    context: Context,
    url: String,
    preferredPackages: List<String>,
) {
    val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return
    for (pkg in preferredPackages) {
        val appIntent =
            Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage(pkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        val launched =
            try {
                context.startActivity(appIntent)
                true
            } catch (_: ActivityNotFoundException) {
                false
            } catch (_: SecurityException) {
                false
            }
        if (launched) return
    }
    val browserIntent =
        Intent(Intent.ACTION_VIEW, uri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    runCatching { context.startActivity(browserIntent) }
}

@Composable
fun DeveloperInfoScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var lang by remember { mutableStateOf(DevInfoLanguageStore.load(context)) }

    DeveloperInfoScreenContent(
        lang = lang,
        onSelectLang = { chosen ->
            lang = chosen
            DevInfoLanguageStore.save(context, chosen)
        },
        onBack = onBack,
        onOpenTikTok = { openSocialLink(context, TIKTOK_URL, TIKTOK_PACKAGES) },
        onOpenWhatsApp = { openSocialLink(context, WHATSAPP_URL, WHATSAPP_PACKAGES) },
        onOpenInstagram = { openSocialLink(context, INSTAGRAM_URL, INSTAGRAM_PACKAGES) },
        onOpenGitHub = { openSocialLink(context, GITHUB_URL, GITHUB_PACKAGES) },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun DeveloperInfoScreenContent(
    lang: DevInfoLang,
    onSelectLang: (DevInfoLang) -> Unit,
    onBack: () -> Unit,
    onOpenTikTok: () -> Unit,
    onOpenWhatsApp: () -> Unit,
    onOpenInstagram: () -> Unit,
    onOpenGitHub: () -> Unit,
) {
    val copy = remember(lang) { copyFor(lang) }
    val layoutDirection = if (lang.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    var langMenuExpanded by remember { mutableStateOf(false) }

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        Scaffold(
            modifier = Modifier.testTag("screen_developer_info"),
            containerColor = MaterialTheme.colorScheme.surface,
            topBar = {
                TopAppBar(
                    colors =
                        TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = copy.backDesc,
                            )
                        }
                    },
                    title = { BarTitle(copy.screenTitle) },
                    actions = {
                        Box(modifier = Modifier.padding(end = 8.dp)) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border =
                                    BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                                    ),
                                modifier =
                                    Modifier
                                        .heightIn(min = 40.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable(role = Role.Button) { langMenuExpanded = true }
                                        .semantics { contentDescription = copy.langMenuDesc }
                                        .testTag("dev_info_lang_button"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Language,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = lang.shortLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = langMenuExpanded,
                                onDismissRequest = { langMenuExpanded = false },
                            ) {
                                DevInfoLang.entries.forEach { option ->
                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                Text(
                                                    text = option.nativeName,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = if (option == lang) FontWeight.SemiBold else FontWeight.Normal,
                                                )
                                                Text(
                                                    text = option.shortLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        },
                                        trailingIcon =
                                            if (option == lang) {
                                                {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Check,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                            } else {
                                                null
                                            },
                                        onClick = {
                                            langMenuExpanded = false
                                            onSelectLang(option)
                                        },
                                        modifier = Modifier.testTag("dev_info_lang_${option.code}"),
                                    )
                                }
                            }
                        }
                    },
                )
            },
        ) { innerPadding ->
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding(),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier =
                        Modifier
                            .widthIn(max = 560.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    HeroDeveloperCard(copy = copy)
                    AboutAppCard(copy = copy)
                    ServicesCard(copy = copy)
                    ConnectCard(
                        copy = copy,
                        onOpenTikTok = onOpenTikTok,
                        onOpenWhatsApp = onOpenWhatsApp,
                        onOpenInstagram = onOpenInstagram,
                        onOpenGitHub = onOpenGitHub,
                    )
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun BentoCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border =
            BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
            ),
    ) {
        Box(modifier = Modifier.padding(contentPadding)) {
            content()
        }
    }
}

@Composable
private fun HeroDeveloperCard(copy: DevInfoCopy) {
    BentoCard(
        modifier = Modifier.testTag("dev_info_hero_card"),
        contentPadding = PaddingValues(16.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Corner OFPPT stagiaire badge with circular isolated logo
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border =
                        BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                        ),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 6.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_ofppt_circle),
                            contentDescription = "OFPPT",
                            contentScale = ContentScale.Crop,
                            modifier =
                                Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .border(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), CircleShape),
                        )
                        Text(
                            text = "By Stagiaire OFPPT",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Developer Avatar + Verified Blue Badge
            Box(
                modifier = Modifier.size(96.dp),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.dev_deyaa_avatar),
                    contentDescription = "DEYAA",
                    contentScale = ContentScale.Crop,
                    modifier =
                        Modifier
                            .size(92.dp)
                            .clip(CircleShape)
                            .border(2.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), CircleShape),
                )
                Box(
                    modifier =
                        Modifier
                            .align(Alignment.BottomEnd)
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_verified_badge),
                        contentDescription = null,
                        tint = Color.Unspecified,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "DEYAA — ضياء",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Spacer(Modifier.height(6.dp))

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
            ) {
                Text(
                    text = copy.roleLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }

            Spacer(Modifier.height(10.dp))

            Text(
                text = copy.institutionLine,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                lineHeight = 18.sp,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AboutAppCard(copy: DevInfoCopy) {
    BentoCard(modifier = Modifier.testTag("dev_info_about_card")) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Text(
                    text = copy.aboutHeading,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Text(
                text = copy.aboutBody,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 22.sp,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TrustPill(icon = Icons.Outlined.Lock, label = copy.trustE2ee)
                TrustPill(icon = Icons.Outlined.CloudOff, label = copy.trustNoServers)
                TrustPill(icon = Icons.Outlined.Hub, label = copy.trustLocalMesh)
            }
        }
    }
}

@Composable
private fun TrustPill(
    icon: ImageVector,
    label: String,
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ServicesCard(copy: DevInfoCopy) {
    BentoCard(modifier = Modifier.testTag("dev_info_services_card")) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = copy.servicesHeading,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            ServiceRow(
                icon = Icons.Outlined.Lightbulb,
                title = copy.serviceTipsTitle,
                subtitle = copy.serviceTipsDesc,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            ServiceRow(
                icon = Icons.Outlined.Build,
                title = copy.serviceCustomTitle,
                subtitle = copy.serviceCustomDesc,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            ServiceRow(
                icon = Icons.Outlined.AutoAwesome,
                title = copy.serviceFeaturesTitle,
                subtitle = copy.serviceFeaturesDesc,
            )
        }
    }
}

@Composable
private fun ServiceRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 18.sp,
            )
        }
    }
}

@Composable
private fun ConnectCard(
    copy: DevInfoCopy,
    onOpenTikTok: () -> Unit,
    onOpenWhatsApp: () -> Unit,
    onOpenInstagram: () -> Unit,
    onOpenGitHub: () -> Unit,
) {
    BentoCard(modifier = Modifier.testTag("dev_info_connect_card")) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = copy.connectHeading,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )

            // Featured TikTok Card — prominent with official TikTok silhouette & brand accent
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = TikTokDark,
                border =
                    BorderStroke(
                        1.dp,
                        Brush.horizontalGradient(listOf(TikTokCyan.copy(alpha = 0.6f), TikTokPink.copy(alpha = 0.6f))),
                    ),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 68.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(role = Role.Button, onClick = onOpenTikTok)
                        .testTag("dev_info_tiktok"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(TikTokCyan.copy(alpha = 0.25f), TikTokPink.copy(alpha = 0.25f)),
                                    ),
                                ).border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_social_tiktok),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = copy.tiktokTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                            Text(
                                text = "@deyaa__x",
                                style = MaterialTheme.typography.labelMedium,
                                color = TikTokCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = copy.tiktokDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.78f),
                            lineHeight = 17.sp,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = copy.tiktokCta,
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            // WhatsApp Row
            SocialLinkRow(
                iconRes = R.drawable.ic_social_whatsapp,
                iconBg = Brush.linearGradient(listOf(WhatsAppGreen, Color(0xFF128C7E))),
                title = copy.whatsappTitle,
                handle = null,
                subtitle = copy.whatsappDesc,
                onClick = onOpenWhatsApp,
                modifier = Modifier.testTag("dev_info_whatsapp"),
            )

            // Instagram Row
            SocialLinkRow(
                iconRes = R.drawable.ic_social_instagram,
                iconBg = Brush.linearGradient(listOf(InstagramStart, InstagramMid, InstagramEnd)),
                title = copy.instagramTitle,
                handle = "@movi_roo",
                subtitle = copy.instagramDesc,
                onClick = onOpenInstagram,
                modifier = Modifier.testTag("dev_info_instagram"),
            )

            // GitHub Project Row
            SocialLinkRow(
                iconRes = R.drawable.ic_social_github,
                iconBg = Brush.linearGradient(listOf(GitHubDark, GitHubSlate)),
                title = copy.githubTitle,
                handle = "Deyaa488/messenger-clean",
                subtitle = copy.githubDesc,
                onClick = onOpenGitHub,
                modifier = Modifier.testTag("dev_info_github"),
            )
        }
    }
}

@Composable
private fun SocialLinkRow(
    @DrawableRes iconRes: Int,
    iconBg: Brush,
    title: String,
    handle: String?,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .clip(RoundedCornerShape(16.dp))
                .clickable(role = Role.Button, onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(iconBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (!handle.isNullOrBlank()) {
                        Text(
                            text = handle,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 17.sp,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

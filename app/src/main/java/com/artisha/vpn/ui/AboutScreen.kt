package com.artisha.vpn.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.artisha.vpn.BuildConfig
import com.artisha.vpn.rust.RustCore
import com.artisha.vpn.ui.theme.Artisha

/**
 * Full «About» page: product story, the Rust core spotlight, real technology stack,
 * capabilities, system information, honest telemetry disclosure, support and licenses.
 */
@Composable
fun AboutScreen(
    onBack: () -> Unit,
    onShowLicense: () -> Unit,
    onOpenTelegram: () -> Unit,
    onOpenEmail: () -> Unit,
    onOpenWebsite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Artisha.colors
    Column(modifier.fillMaxSize().background(colors.background).statusBarsPadding().navigationBarsPadding()) {
        TopBarBack(title = "О приложении", onBack = onBack)
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(10.dp))
            ArtishaMark(Modifier.size(78.dp))
            Spacer(Modifier.height(14.dp))
            BrandLockup()
            Spacer(Modifier.height(8.dp))
            ArtishaPill(
                text = "ВЕРСИЯ ${BuildConfig.VERSION_NAME} · ANDROID",
                contentColor = colors.textSecondary,
                background = colors.surface,
            )
            Spacer(Modifier.height(22.dp))
            Text(
                "Ваш сервер.\nВаш VPN.",
                style = Artisha.type.headline.copy(fontSize = 29.sp, lineHeight = 34.sp),
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "Artisha Connect — нативный Android-клиент для вашего VPN-сервера. Собственное Rust-ядро, настоящий sing-box и интерфейс, который приятно открывать каждый день.",
                style = Artisha.type.bodySmall.copy(fontSize = 13.5.sp, lineHeight = 21.sp),
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))

            SectionLabel("ArtishaCore · Сердце приложения", Modifier.fillMaxWidth())
            CoreShowcaseCard()

            Spacer(Modifier.height(22.dp))
            SectionLabel("НА ЧЁМ НАПИСАНО", Modifier.fillMaxWidth())
            ArtishaCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 2.dp)) {
                SettingRow(
                    icon = Icons.Rounded.Apps,
                    title = "Интерфейс · Kotlin + Jetpack Compose",
                    subtitle = "Material 3, шрифт Manrope, плавные анимации, тёмная и светлая тема, экспериментальная палитра.",
                    showChevron = false,
                )
                CardDivider()
                SettingRow(
                    icon = Icons.Rounded.Bolt,
                    iconTint = colors.accentSecondary,
                    title = "VPN-движок · sing-box ${BuildConfig.SING_BOX_VERSION}",
                    subtitle = "libbox: VLESS Reality/TLS, Trojan, Hysteria2, TUIC, VMess, Shadowsocks, AnyTLS. TUN и системный прокси.",
                    showChevron = false,
                )
                CardDivider()
                SettingRow(
                    icon = Icons.Rounded.VerifiedUser,
                    iconTint = colors.connected,
                    title = "Логика · ArtishaCore ${BuildConfig.ARTISHA_CORE_VERSION} · Rust + JNI",
                    subtitle = "Подписки, конфиги, DNS и маршрутизация, OTA, SHA-256, редакция логов и insights.",
                    showChevron = false,
                )
                CardDivider()
                SettingRow(
                    icon = Icons.Rounded.History,
                    title = "Платформа · Android 7.0+ (API 24+)",
                    subtitle = "Нативный VpnService, Kotlin Coroutines и Flow. Сборка Gradle, установка APK, обновления по OTA.",
                    showChevron = false,
                )
            }

            Spacer(Modifier.height(22.dp))
            SectionLabel("Почему ArtishaCore — наша гордость", Modifier.fillMaxWidth())
            ArtishaCard(
                modifier = Modifier.fillMaxWidth(),
                background = colors.surfaceElevated,
                borderColor = colors.accent.copy(alpha = 0.30f),
                contentPadding = PaddingValues(18.dp),
            ) {
                Text(
                    "Собственное ядро, а не тонкая обёртка",
                    style = Artisha.type.title.copy(fontSize = 19.sp),
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "ArtishaCore — наш собственный слой логики на Rust. Пока Compose рисует интерфейс, а sing-box держит туннель, ядро берёт на себя самое хрупкое: разбор форматов, сборку конфигурации, проверку обновлений и защиту секретов. И делает это быстро, строго и одинаково на Android и Windows.",
                    style = Artisha.type.bodySmall.copy(fontSize = 12.6.sp, lineHeight = 19.sp),
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(10.dp))
                CorePoint(
                    icon = Icons.Rounded.VerifiedUser,
                    tint = colors.connected,
                    title = "Один мозг — две платформы",
                    text = "Android и Windows используют один и тот же Rust-код через JNI. Одинаковые правила, одинаковые исправления, никаких расхождений между версиями.",
                )
                CorePoint(
                    icon = Icons.Rounded.Bolt,
                    tint = colors.accentSecondary,
                    title = "Скорость Rust без сборщика мусора",
                    text = "Разбор подписок, сборка sing-box-конфига и проверка метаданных выполняются нативным кодом. Меньше аллокаций и задержек — больше ресурсов интерфейсу и VPN.",
                )
                CorePoint(
                    icon = Icons.Rounded.Lock,
                    tint = colors.accent,
                    title = "Безопасность по умолчанию",
                    text = "Rust проверяет работу с памятью ещё на этапе компиляции. Строгие парсеры, SHA-256 для обновлений, редакция паролей, ключей и токенов в журналах, безопасное извлечение хоста из URL.",
                )
                CorePoint(
                    icon = Icons.Rounded.Tune,
                    tint = colors.info,
                    title = "Умеет больше, чем кажется",
                    text = "VLESS/Reality, Hysteria2, TUIC, VMess, Trojan, Shadowsocks, AnyTLS, sing-box/Xray JSON, WireGuard и share-ссылки. DNS-пресеты и свой DoH, правила по доменам, IP и портам, URLTest, OTA-манифест и subscription metadata.",
                )
                CorePoint(
                    icon = Icons.Rounded.CheckCircle,
                    tint = colors.connected,
                    title = "Умные insights",
                    text = "Медиана и jitter задержек, оценка качества линии, доля неответивших серверов, определение источника конфига (свой или сторонний) и безопасная подпись подписки без URL-пути и токенов.",
                )
                CorePoint(
                    icon = Icons.Rounded.History,
                    tint = colors.warning,
                    title = "Незаметный герой — с надёжным запасом",
                    text = "Ядро тихо работает в фоне и проверяется десятками Rust-тестов. Если native-библиотека недоступна, приложение не падает: проверенный Kotlin-резерв подхватывает задачу автоматически.",
                )
            }

            Spacer(Modifier.height(22.dp))
            SectionLabel("ВОЗМОЖНОСТИ", Modifier.fillMaxWidth())
            ArtishaCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 2.dp)) {
                SettingRow(
                    icon = Icons.Rounded.Bolt,
                    title = "Ядро sing-box ${BuildConfig.SING_BOX_VERSION}",
                    subtitle = "Настоящий туннель, а не браузерный прокси. Поддержка современных протоколов и смарт-маршрутизации.",
                    showChevron = false,
                )
                CardDivider()
                SettingRow(
                    icon = Icons.Rounded.Lock,
                    iconTint = colors.connected,
                    title = "Шифрованный DNS",
                    subtitle = "DoH через туннель, bootstrap-запрос напрямую, пресеты и собственный DoH-хост.",
                    showChevron = false,
                )
                CardDivider()
                SettingRow(
                    icon = Icons.Rounded.Tune,
                    iconTint = colors.info,
                    title = "Гибкая маршрутизация",
                    subtitle = "Умный режим с обходом РФ, глобальный туннель, блокировка рекламы, раздельный туннель и свои правила.",
                    showChevron = false,
                )
                CardDivider()
                SettingRow(
                    icon = Icons.Rounded.CheckCircle,
                    iconTint = colors.connected,
                    title = "Защита и контроль",
                    subtitle = "Watchdog с failover, kill switch, выбор сервера, пинг-качество, статистика трафика и журнал за 3 дня.",
                    showChevron = false,
                )
            }

            Spacer(Modifier.height(22.dp))
            SectionLabel("СИСТЕМА", Modifier.fillMaxWidth())
            ArtishaCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                InfoLine("Приложение", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                InfoLine("VPN-ядро", "sing-box ${BuildConfig.SING_BOX_VERSION} · libbox")
                InfoLine("Rust-ядро", RustCore.displayVersion())
                InfoLine("Интерфейс", "Kotlin · Jetpack Compose · Material 3")
                InfoLine("Android", "${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}")
                InfoLine("Архитектура", Build.SUPPORTED_ABIS.firstOrNull() ?: "—")
                InfoLine("Сборка", "Gradle · APK · OTA через GitHub Releases")
            }

            Spacer(Modifier.height(22.dp))
            SectionLabel("ПРИВАТНОСТЬ И ТЕЛЕМЕТРИЯ", Modifier.fillMaxWidth())
            ArtishaCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                Text(
                    "Без рекламных SDK и сторонних трекеров",
                    style = Artisha.type.bodySmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 12.8.sp),
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(7.dp))
                Text(
                    "Для диагностики приложение раз в 15 секунд отправляет на официальный сервер Artisha короткий heartbeat: версию приложения, модель устройства и технический идентификатор, IP (его определяет сервер), состояние VPN, выбранный профиль, протокол, источник и название/хост подписки. От адреса подписки передаётся только SHA-256 — сам URL, логины и ключи не отправляются. Приблизительное местоположение вычисляется сервером по IP.",
                    style = Artisha.type.bodySmall.copy(fontSize = 12.1.sp, lineHeight = 18.sp),
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Журнал подключений хранится локально до 3 дней и уходит разработчику только по кнопке «Отправить лог». Доступ к статистике использования нужен исключительно для VPN-детект-щита. Рекламы и передачи данных третьим лицам нет.",
                    style = Artisha.type.bodySmall.copy(fontSize = 12.1.sp, lineHeight = 18.sp),
                    color = colors.textSecondary,
                )
            }

            Spacer(Modifier.height(22.dp))
            SectionLabel("ПОДДЕРЖКА", Modifier.fillMaxWidth())
            SupportCard(
                onTelegram = onOpenTelegram,
                onEmail = onOpenEmail,
                onWebsite = onOpenWebsite,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(22.dp))
            SectionLabel("ОТКРЫТЫЙ КОД И ЛИЦЕНЗИИ", Modifier.fillMaxWidth())
            ArtishaCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                Text(
                    "Artisha Connect и ArtishaCore распространяются под GNU GPL v3.0. VPN-движок sing-box © SagerNet contributors — тоже GPL-3.0. Шрифт Manrope — SIL OFL 1.1. Исходный код приложения и ядра доступен вместе с релизом.",
                    style = Artisha.type.bodySmall,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(14.dp))
                SecondaryButton(
                    text = "Открыть лицензию GPL-3.0",
                    onClick = onShowLicense,
                    modifier = Modifier.fillMaxWidth(),
                    height = 46.dp,
                )
            }
            Spacer(Modifier.height(24.dp))
            Text(
                "Artisha Studio · Сделано с любовью к приватности",
                style = Artisha.type.caption,
                color = colors.textTertiary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(26.dp))
        }
    }
}

@Composable
private fun CoreShowcaseCard() {
    val colors = Artisha.colors
    ArtishaCard(
        modifier = Modifier.fillMaxWidth(),
        background = colors.surfaceElevated,
        borderColor = colors.accent.copy(alpha = 0.32f),
        contentPadding = PaddingValues(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(colors.accent.copy(alpha = 0.14f))
                    .border(1.dp, colors.accent.copy(alpha = 0.30f), RoundedCornerShape(15.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Bolt, contentDescription = null, tint = colors.accentSecondary, modifier = Modifier.size(25.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "ArtishaCore",
                    style = Artisha.type.overline.copy(fontSize = 9.5.sp, letterSpacing = 1.3.sp),
                    color = colors.accentSecondary,
                )
                Text(
                    "Собственное Rust-ядро",
                    style = Artisha.type.title.copy(fontSize = 18.sp),
                    color = colors.textPrimary,
                )
            }
            ArtishaPill(
                text = "RUST",
                contentColor = colors.accentSecondary,
                background = colors.accent.copy(alpha = 0.12f),
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "Пока Compose рисует интерфейс, а sing-box держит туннель, ArtishaCore берёт на себя самое хрупкое: разбор подписок и форматов, сборку конфигурации, DNS и маршрутизацию, проверку обновлений и защиту секретов. Один и тот же Rust-код работает на Android и Windows — быстро, строго и предсказуемо.",
            style = Artisha.type.bodySmall.copy(fontSize = 12.5.sp, lineHeight = 19.sp),
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CoreStat(BuildConfig.ARTISHA_CORE_VERSION, "версия ядра", Modifier.weight(1f))
            CoreStat("JNI", "нативный мост", Modifier.weight(1f))
            CoreStat("GPL-3.0", "открытый код", Modifier.weight(1f))
        }
    }
}

@Composable
private fun CoreStat(value: String, caption: String, modifier: Modifier = Modifier) {
    val colors = Artisha.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface)
            .border(1.dp, colors.outlineSoft, RoundedCornerShape(14.dp))
            .padding(horizontal = 8.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, style = Artisha.type.title.copy(fontSize = 15.sp), color = colors.textPrimary, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(caption, style = Artisha.type.caption.copy(fontSize = 10.sp), color = colors.textTertiary, maxLines = 1)
    }
}

@Composable
private fun CorePoint(icon: ImageVector, tint: Color, title: String, text: String) {
    val colors = Artisha.colors
    Row(Modifier.fillMaxWidth().padding(top = 11.dp), verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tint.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = Artisha.type.bodySmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp), color = colors.textPrimary)
            Spacer(Modifier.height(2.dp))
            Text(text, style = Artisha.type.bodySmall.copy(fontSize = 11.8.sp, lineHeight = 17.sp), color = colors.textSecondary)
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    val colors = Artisha.colors
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
        Text(label, style = Artisha.type.bodySmall, color = colors.textSecondary, modifier = Modifier.width(112.dp))
        Text(value, style = Artisha.type.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = colors.textPrimary, modifier = Modifier.weight(1f))
    }
}

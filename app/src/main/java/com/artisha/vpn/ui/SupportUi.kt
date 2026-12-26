package com.artisha.vpn.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Send
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.artisha.vpn.ui.theme.Artisha

/** Official contacts, intentionally kept in one place so UI, docs and tests stay in sync. */
object SupportLinks {
    const val TELEGRAM_HANDLE = "@artishadev"
    const val TELEGRAM_URL = "https://t.me/artishadev"
    const val EMAIL = "artproduction.community@gmail.com"
    const val EMAIL_URL = "mailto:artproduction.community@gmail.com?subject=Artisha%20Connect"
    const val WEBSITE_HOST = "artishavpn.hopto.org"
    const val WEBSITE_URL = "https://artishavpn.hopto.org/"
    const val WEBSITE_LOGIN_URL = "https://artishavpn.hopto.org/auth/google"
}

/**
 * Support card reused in «Ещё» and «О приложении».
 * Rows open the Telegram app/browser, the mail app or the official website (cabinet, subscription, news).
 */
@Composable
fun SupportCard(
    onTelegram: () -> Unit,
    onEmail: () -> Unit,
    onWebsite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Artisha.colors
    ArtishaCard(modifier = modifier, contentPadding = PaddingValues(vertical = 2.dp)) {
        SettingRow(
            icon = Icons.Rounded.Send,
            iconTint = colors.accentSecondary,
            title = "Telegram-поддержка",
            subtitle = "${SupportLinks.TELEGRAM_HANDLE} · отвечаем в Telegram",
            onClick = onTelegram,
        )
        CardDivider()
        SettingRow(
            icon = Icons.Rounded.Email,
            iconTint = colors.accent,
            title = "Почта поддержки",
            subtitle = SupportLinks.EMAIL,
            onClick = onEmail,
        )
        CardDivider()
        SettingRow(
            icon = Icons.Rounded.Language,
            iconTint = colors.connected,
            title = "Официальный сайт",
            subtitle = "${SupportLinks.WEBSITE_HOST} · личный кабинет",
            onClick = onWebsite,
        )
    }
}

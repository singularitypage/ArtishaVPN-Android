package com.artisha.vpn.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.artisha.vpn.BuildConfig
import com.artisha.vpn.rust.RustCore
import com.artisha.vpn.ui.theme.Artisha

object ExperimentalNoticeState {
    const val PREFS_NAME = "artisha_notices"
    const val KEY_LAST_SEEN_VERSION = "experimental_notice_version_code"

    /**
     * One notice per experimental versionCode. Besides the legacy "-experimental" suffix in tests,
     * builds carrying the Rust experimental core can opt in through [rustExperimental] even when
     * the public version label is a plain number such as 1.5.1.
     */
    fun shouldShow(
        versionName: String,
        versionCode: Int,
        lastSeenVersionCode: Int,
        rustExperimental: Boolean = false,
    ): Boolean = (rustExperimental || versionName.contains("experimental", ignoreCase = true)) && lastSeenVersionCode != versionCode
}

/**
 * One-time in-app notice shown on the first launch after installing/updating to an experimental build.
 * It is deliberately an in-app dialog (not a system notification) so it is seen before the user
 * starts using the test build. Seen state is saved by ArtishaRoot in SharedPreferences.
 */
@Composable
fun ExperimentalRustNotice(onDismiss: () -> Unit) {
    val colors = Artisha.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceElevated,
        shape = RoundedCornerShape(26.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ArtishaMark(Modifier.size(38.dp))
                Spacer(Modifier.width(11.dp))
                Column {
                    Text(
                        "Экспериментальная сборка",
                        style = Artisha.type.title.copy(fontSize = 20.sp),
                        color = colors.textPrimary,
                    )
                    Text(
                        "Artisha Connect ${BuildConfig.VERSION_NAME}",
                        style = Artisha.type.caption,
                        color = colors.textTertiary,
                    )
                }
            }
        },
        text = {
            Column {
                ArtishaPill(
                    "RUST CORE · ЭКСПЕРИМЕНТ",
                    colors.warning,
                    colors.surfaceHigh,
                    leadingDot = colors.warning,
                )
                Spacer(Modifier.height(13.dp))
                Text(
            "Это тестовая версия. Разбор подписок и сборка конфигурации sing-box в ней переведены на Rust-ядро ArtishaCore.",
                    style = Artisha.type.bodySmall.copy(fontSize = 13.sp, lineHeight = 19.sp),
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "• Интерфейс, VPN-сервис и OTA пока остаются на Kotlin.\n• Возможны ошибки: это эксперимент. Если Rust-ядро даст сбой, приложение автоматически использует прежний Kotlin-код.\n• Телеметрия в этой сборке не включена.",
                    style = Artisha.type.bodySmall.copy(fontSize = 12.5.sp, lineHeight = 18.sp),
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "Загруженное ядро: ${RustCore.displayVersion()}",
                    style = Artisha.type.caption.copy(fontSize = 10.5.sp),
                    color = colors.textTertiary,
                )
            }
        },
        confirmButton = {
            PrimaryButton(
                text = "Понятно",
                onClick = onDismiss,
                height = 44.dp,
            )
        },
    )
}

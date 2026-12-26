package com.artisha.vpn.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.artisha.vpn.ui.theme.Artisha
import com.artisha.vpn.vpn.KeepAliveController
import com.artisha.vpn.vpn.KeepAliveStore

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

/**
 * "Stay alive" assistant for Oppo/OnePlus/Realme ColorOS 16/17 and other Chinese OEM ROMs.
 * The app does everything Android permits (foreground VPN + separate :guard process + alarm +
 * boot receiver); the remaining kill protection requires the user to allow autostart/background
 * activity and to lock the card in recents, so this screen deep-links to those settings.
 */
@Composable
fun KeepAliveScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val colors = Artisha.colors
    val context = LocalContext.current
    val activity = context.findActivity()
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumeTick by remember { mutableStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val batteryFree = remember(resumeTick) { KeepAliveController.isIgnoringBatteryOptimizations(context) }
    val notifications = remember(resumeTick) { KeepAliveController.notificationsEnabled(context) }
    val wanted = remember(resumeTick) { KeepAliveStore.wanted(context) }
    val manufacturer = listOf(Build.MANUFACTURER, Build.BRAND).filter { it.isNotBlank() }.distinct().joinToString(" / ")
    val isColorOs = listOf("oppo", "oneplus", "realme", "oplus").any {
        Build.MANUFACTURER.contains(it, true) || Build.BRAND.contains(it, true)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState()),
    ) {
        TopBarBack(title = "Живучесть в системе", onBack = onBack)
        Column(Modifier.padding(horizontal = 20.dp)) {
            Text(
                "Artisha Connect · защита процесса",
                style = Artisha.type.overline,
                color = colors.accentSecondary,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Чтобы VPN не выключался после свайпа в недавних",
                style = Artisha.type.headline.copy(fontSize = 25.sp),
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Android разрешает приложению работать в фоне, но не может запретить пользователю или прошивке принудительно остановить процесс. На ColorOS 16/17 для Oppo, OnePlus и Realme свайп в «недавних» как раз делает это. Ниже — что уже делает приложение и что нужно разрешить в системе.",
                style = Artisha.type.bodySmall,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(16.dp))

            ArtishaCard(contentPadding = PaddingValues(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SettingIconBox(Icons.Rounded.Shield, tint = colors.connected)
                    Spacer(Modifier.size(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Защита процесса", style = Artisha.type.cardTitle, color = colors.textPrimary)
                        Text(
                            if (wanted) "Активна · :guard следит за VPN в отдельном процессе" else "Включится при следующем подключении VPN",
                            style = Artisha.type.bodySmall,
                            color = if (wanted) colors.connected else colors.textSecondary,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                KeepAliveStatusRow("Игнорирование оптимизации батареи", if (batteryFree) "Разрешено" else "Нужно разрешить", batteryFree)
                KeepAliveStatusRow("Уведомления", if (notifications) "Разрешены" else "Выключены — проверьте настройки", notifications)
                KeepAliveStatusRow("Фоновая служба и сторожевой процесс", "START_STICKY · :guard · AlarmManager", true)
                KeepAliveStatusRow("Перезапуск после перезагрузки", "BootReceiver · если VPN был включён", true)
            }

            Spacer(Modifier.height(14.dp))
            PrimaryButton(
                text = if (isColorOs) "Автозапуск ColorOS / Oppo / OnePlus" else "Разрешить автозапуск",
                onClick = { activity?.let { KeepAliveController.openAutoStartSettings(it) } },
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Rounded.Bolt,
            )
            Spacer(Modifier.height(10.dp))
            SecondaryButton(
                text = "Без ограничений батареи",
                onClick = { activity?.let { KeepAliveController.openBatterySettings(it) } },
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Rounded.Autorenew,
            )
            Spacer(Modifier.height(8.dp))
            SecondaryButton(
                text = "Настройки приложения",
                onClick = { activity?.let { KeepAliveController.openAppDetails(it) } },
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Rounded.Lock,
            )

            Spacer(Modifier.height(18.dp))
            SectionLabel("COLOROS 16 / 17 · ОПТИМАЛЬНЫЙ ПОРЯДОК")
            ArtishaCard(contentPadding = PaddingValues(16.dp)) {
                Text(
                    if (isColorOs) "Обнаружено устройство: $manufacturer" else "У вас $manufacturer · Android ${Build.VERSION.RELEASE}. Инструкция ниже всё равно полезна для Oppo/OnePlus/Realme.",
                    style = Artisha.type.caption.copy(fontWeight = FontWeight.Bold),
                    color = colors.accentSecondary,
                )
                Spacer(Modifier.height(12.dp))
                KeepAliveStep("01", "Откройте «Автозапуск ColorOS» кнопкой выше и разрешите Artisha Connect. Если производитель переименовал пункт, ищите: Настройки → Приложения → Artisha Connect → Автозапуск / Разрешить автозапуск.")
                KeepAliveStep("02", "Там же включите «Разрешить работу в фоне» (Allow background activity) и «Не ограничивать батарею». В новых ColorOS это может быть отдельный пункт «Экономия батареи».")
                KeepAliveStep("03", "В «Настройки → Батарея → Оптимизация батареи» выберите Artisha Connect → «Не оптимизировать». Наш запрос «Без ограничений батареи» открывает этот экран.")
                KeepAliveStep("04", "Откройте недавние приложения, потяните карточку Artisha Connect вниз или нажмите ⋮/на значок замка → «Заблокировать». Заблокированную карточку ColorOS не должна выгружать свайпом.")
                KeepAliveStep("05", "В «Настройки → Приложения → Artisha Connect → Батарея» выключите «Приостанавливать работу при простое» и «Ограничивать фоновую активность», если они есть.")
                Spacer(Modifier.height(8.dp))
                Text(
                    "После каждого обновления APK ColorOS может сбросить часть разрешений — проверьте этот экран снова. Принудительная остановка через «Остановить» в настройках или свайп по заблокированной карточке всё равно убьёт процесс: это ограничение Android/прошивки, а не ошибка приложения.",
                    style = Artisha.type.bodySmall,
                    color = colors.textTertiary,
                )
            }

            Spacer(Modifier.height(16.dp))
            SectionLabel("ЧТО ДЕЛАЕТ САМО ПРИЛОЖЕНИЕ")
            ArtishaCard(contentPadding = PaddingValues(16.dp)) {
                KeepAliveBullet("VPN — foreground VpnService с START_STICKY: если система убивает сервис не по вашей команде, Android пытается перезапустить его и восстановить туннель.")
                KeepAliveBullet("Отдельный процесс :guard (KeepAliveService) проверяет VPN каждые 3 секунды и запускает его заново, если основной процесс исчез.")
                KeepAliveBullet("При свайпе из недавних onTaskRemoved ставит AlarmManager на перезапуск сторожа через ~0,8 секунды — даже если процесс уже убили.")
                KeepAliveBullet("BootReceiver поднимает VPN после перезагрузки и после обновления APK, если защита была активна.")
                KeepAliveBullet("Обе службы не дают себя остановить через жест «очистить всё» на AOSP и глобальных прошивках; китайская ColorOS всё равно может убить пакет, поэтому важны автозапуск и блокировка карточки.")
            }

            Spacer(Modifier.height(16.dp))
            SectionLabel("ДРУГИЕ КИТАЙСКИЕ ПРОШИВКИ")
            ArtishaCard(contentPadding = PaddingValues(16.dp)) {
                KeepAliveBullet("Xiaomi / HyperOS: разрешите автозапуск, включите «Показывать на экране блокировки» и снимите экономию батареи; в недавних закрепите карточку замком.")
                KeepAliveBullet("vivo / OriginOS, Realme UI, One UI: «Не ограничивать фоновую активность» + автозапуск. Кнопка выше пробует открыть нужный OEM-экран, а если его нет — стандартные настройки приложения.")
                KeepAliveBullet("Глобальные прошивки (Pixel, AOSP): обычно достаточно не отключать уведомление VPN и разрешить работу в фоне; свайп в недавних не должен убивать foreground VpnService.")
            }

            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Info, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(6.dp))
                Text(
                    "Агрессивная защита работает всегда, когда VPN подключён. Отдельного переключателя нет — она включена автоматически.",
                    style = Artisha.type.caption,
                    color = colors.textTertiary,
                )
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun KeepAliveStatusRow(title: String, value: String, good: Boolean) {
    val colors = Artisha.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(title, style = Artisha.type.bodySmall, color = colors.textSecondary, modifier = Modifier.weight(1f))
        Text(
            value,
            style = Artisha.type.caption.copy(fontWeight = FontWeight.SemiBold),
            color = if (good) colors.connected else colors.warning,
        )
    }
}

@Composable
private fun KeepAliveStep(number: String, text: String) {
    val colors = Artisha.colors
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        Text(
            number,
            style = Artisha.type.caption.copy(fontWeight = FontWeight.ExtraBold),
            color = colors.accentSecondary,
            modifier = Modifier.padding(end = 10.dp, top = 1.dp),
        )
        Text(text, style = Artisha.type.bodySmall, color = colors.textSecondary, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun KeepAliveBullet(text: String) {
    val colors = Artisha.colors
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Text("•", style = Artisha.type.body, color = colors.accentSecondary, modifier = Modifier.padding(end = 9.dp))
        Text(text, style = Artisha.type.bodySmall, color = colors.textSecondary, modifier = Modifier.weight(1f))
    }
}

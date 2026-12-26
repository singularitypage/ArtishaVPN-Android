package com.artisha.vpn.core

/** Common Android package sets for one-tap split-tunnel templates. */
data class AppPreset(val title: String, val packages: Set<String>)

val appPresets: List<AppPreset> = listOf(
    AppPreset(
        "Браузеры",
        setOf(
            "com.android.chrome", "org.mozilla.firefox", "com.yandex.browser", "com.brave.browser",
            "com.microsoft.emmx", "com.opera.browser", "com.sec.android.app.sbrowser",
        ),
    ),
    AppPreset(
        "Мессенджеры",
        setOf(
            "org.telegram.messenger", "org.telegram.messenger.web", "com.whatsapp", "com.whatsapp.w4b",
            "com.viber.voip", "com.discord", "com.google.android.apps.messaging", "ru.oneme.app",
        ),
    ),
    AppPreset(
        "Банки",
        setOf(
            "ru.sberbankmobile", "com.idamob.tinkoff.android", "ru.vtb24.mobilebanking.android",
            "ru.alfabank.mobile.android", "ru.gazprombank.android.mobilebank", "com.otpbank.otpmobile",
            "ru.psbank.psb",
        ),
    ),
    AppPreset(
        "Игры",
        setOf(
            "com.roblox.client", "com.mojang.minecraftpe", "com.supercell.clashofclans",
            "com.supercell.brawlstars", "com.tencent.ig", "com.epicgames.fortnite",
        ),
    ),
)

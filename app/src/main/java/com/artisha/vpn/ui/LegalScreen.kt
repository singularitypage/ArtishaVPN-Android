package com.artisha.vpn.ui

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.artisha.vpn.ui.theme.Artisha

private data class LegalSection(
    val title: String,
    val blocks: List<Pair<Boolean, String>>,
)

private val legalSectionIcons: List<ImageVector> = listOf(
    Icons.Rounded.Info,
    Icons.Rounded.Shield,
    Icons.Rounded.VerifiedUser,
    Icons.Rounded.Public,
    Icons.Rounded.Lock,
    Icons.Rounded.Bolt,
    Icons.Rounded.Info,
    Icons.Rounded.Autorenew,
    Icons.Rounded.Public,
    Icons.Rounded.Email,
)

/**
 * Full Russian user agreement, loaded from assets/legal/LEGAL-AGREEMENT-RU.md and rendered as a
 * designed document rather than raw Markdown. The legal text is kept as an asset so docs and the
 * in-app page can be updated together.
 */
@Composable
fun LegalAgreementScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Artisha.colors
    val context = LocalContext.current
    val raw = remember {
        runCatching {
            context.assets.open("legal/LEGAL-AGREEMENT-RU.md").bufferedReader().use { it.readText() }
        }.getOrDefault("")
    }
    val sections = remember(raw) { parseLegalAgreement(raw) }

    Column(modifier.fillMaxSize().background(colors.background).statusBarsPadding().navigationBarsPadding()) {
        TopBarBack(title = "Документы", onBack = onBack)
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(Brush.linearGradient(listOf(colors.accentDeep.copy(alpha = 0.72f), colors.surface)))
                    .border(1.dp, colors.accent.copy(alpha = 0.34f), RoundedCornerShape(28.dp)),
            ) {
                Column(Modifier.padding(horizontal = 18.dp, vertical = 18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .background(colors.accentSoft)
                                .border(1.dp, colors.accent.copy(alpha = 0.35f), RoundedCornerShape(15.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = colors.accentSecondary, modifier = Modifier.size(25.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                "ARTISHA CONNECT",
                                style = Artisha.type.overline.copy(fontSize = 10.sp, letterSpacing = 1.2.sp),
                                color = colors.accentSecondary,
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "Пользовательское соглашение",
                                style = Artisha.type.title.copy(fontSize = 21.sp, lineHeight = 26.sp),
                                color = colors.textPrimary,
                            )
                        }
                    }
                    Spacer(Modifier.height(13.dp))
                    Text(
                        "Для пользователей в Российской Федерации",
                        style = Artisha.type.bodySmall.copy(fontSize = 13.sp),
                        color = colors.textSecondary,
                    )
                    Spacer(Modifier.height(11.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        ArtishaPill("Редакция 1.0", colors.textSecondary, colors.surface)
                        ArtishaPill("22 декабря 2026", colors.textSecondary, colors.surface)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            ArtishaCard(
                modifier = Modifier.fillMaxWidth(),
                background = colors.surface,
                borderColor = colors.accent.copy(alpha = 0.26f),
                contentPadding = PaddingValues(15.dp),
            ) {
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                    Box(
                        modifier = Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(colors.accentSoft),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = colors.accentSecondary, modifier = Modifier.size(18.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Коротко", style = Artisha.type.cardTitle.copy(fontSize = 15.sp), color = colors.textPrimary)
                        Spacer(Modifier.height(3.dp))
                        Text(
                            "Artisha Connect помогает защищённо подключаться к вашим серверам для рабочих задач. Использовать его нужно законно и с уважением к законодательству Российской Федерации; приложение не предназначено для обхода ограничений доступа к информации и не гарантирует доступ к заблокированным ресурсам.",
                            style = Artisha.type.bodySmall.copy(fontSize = 13.sp, lineHeight = 19.sp),
                            color = colors.textSecondary,
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            sections.forEachIndexed { index, section ->
                ArtishaCard(
                    modifier = Modifier.fillMaxWidth(),
                    background = colors.surface,
                    borderColor = colors.outlineSoft,
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(30.dp).clip(RoundedCornerShape(10.dp)).background(colors.accentSoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                legalSectionIcons.getOrElse(index) { Icons.Rounded.Info },
                                contentDescription = null,
                                tint = colors.accentSecondary,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            section.title,
                            style = Artisha.type.cardTitle.copy(fontSize = 15.5.sp, lineHeight = 20.sp),
                            color = colors.textPrimary,
                        )
                    }
                    Spacer(Modifier.height(9.dp))
                    section.blocks.forEach { (isBullet, text) ->
                        if (isBullet) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    Modifier.padding(top = 7.dp).size(4.dp).clip(CircleShape).background(colors.accentSecondary),
                                )
                                Text(
                                    text,
                                    style = Artisha.type.bodySmall.copy(fontSize = 13.sp, lineHeight = 19.sp),
                                    color = colors.textSecondary,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        } else {
                            Text(
                                text,
                                style = Artisha.type.bodySmall.copy(fontSize = 13.sp, lineHeight = 19.sp),
                                color = colors.textSecondary,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            Text(
                "Редакция 1.0 · 22 декабря 2026\nArtisha Connect",
                style = Artisha.type.caption.copy(fontSize = 11.sp, lineHeight = 16.sp),
                color = colors.textTertiary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            )
            Spacer(Modifier.height(26.dp))
        }
    }
}

private fun parseLegalAgreement(raw: String): List<LegalSection> {
    val sections = ArrayList<LegalSection>()
    var title: String? = null
    val blocks = ArrayList<Pair<Boolean, String>>()
    fun flush() {
        val current = title
        if (current != null) sections.add(LegalSection(current, blocks.toList()))
        blocks.clear()
    }
    for (rawLine in raw.lines()) {
        val line = rawLine.trim()
        if (line == "---") break
        if (line.startsWith("## ")) {
            flush()
            title = cleanLegalMarkdown(line.removePrefix("## ").trim())
            continue
        }
        if (title == null) continue
        if (line.isEmpty() || line.startsWith("#") || line.startsWith(">")) continue
        if (line.startsWith("- ")) {
            blocks.add(true to cleanLegalMarkdown(line.removePrefix("- ").trim()))
        } else {
            blocks.add(false to cleanLegalMarkdown(line))
        }
    }
    flush()
    return sections
}

private fun cleanLegalMarkdown(value: String): String {
    var text = value.replace("**", "").replace("`", "")
    text = Regex("\\[([^\\]]+)]\\(([^)]+)\\)").replace(text) { match ->
        val label = match.groupValues[1]
        val url = match.groupValues[2]
        if (url.contains(label)) label else "$label — $url"
    }
    return text
}

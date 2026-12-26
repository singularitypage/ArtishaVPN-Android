package com.artisha.vpn.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.artisha.vpn.R
import com.artisha.vpn.core.Profile
import com.artisha.vpn.core.ServerLocation
import com.artisha.vpn.ui.theme.Artisha

/** Bundled public-domain country flags (flagcdn.com, 80 px wide); no network is needed at runtime. */
private val FLAG_RESOURCES: Map<String, Int> = mapOf(
    "SE" to R.drawable.flag_se,
    "FI" to R.drawable.flag_fi,
    "DE" to R.drawable.flag_de,
    "NL" to R.drawable.flag_nl,
    "FR" to R.drawable.flag_fr,
    "GB" to R.drawable.flag_gb,
    "US" to R.drawable.flag_us,
    "CA" to R.drawable.flag_ca,
    "TR" to R.drawable.flag_tr,
    "PL" to R.drawable.flag_pl,
    "EE" to R.drawable.flag_ee,
    "LV" to R.drawable.flag_lv,
    "LT" to R.drawable.flag_lt,
    "CH" to R.drawable.flag_ch,
    "AT" to R.drawable.flag_at,
    "CZ" to R.drawable.flag_cz,
    "RO" to R.drawable.flag_ro,
    "BG" to R.drawable.flag_bg,
    "ES" to R.drawable.flag_es,
    "IT" to R.drawable.flag_it,
    "NO" to R.drawable.flag_no,
    "DK" to R.drawable.flag_dk,
    "IS" to R.drawable.flag_is,
    "IE" to R.drawable.flag_ie,
    "BE" to R.drawable.flag_be,
    "LU" to R.drawable.flag_lu,
    "PT" to R.drawable.flag_pt,
    "GR" to R.drawable.flag_gr,
    "HU" to R.drawable.flag_hu,
    "HR" to R.drawable.flag_hr,
    "RS" to R.drawable.flag_rs,
    "SK" to R.drawable.flag_sk,
    "SI" to R.drawable.flag_si,
    "UA" to R.drawable.flag_ua,
    "MD" to R.drawable.flag_md,
    "GE" to R.drawable.flag_ge,
    "AM" to R.drawable.flag_am,
    "KZ" to R.drawable.flag_kz,
    "AE" to R.drawable.flag_ae,
    "IL" to R.drawable.flag_il,
    "JP" to R.drawable.flag_jp,
    "SG" to R.drawable.flag_sg,
    "HK" to R.drawable.flag_hk,
    "CN" to R.drawable.flag_cn,
    "TW" to R.drawable.flag_tw,
    "KR" to R.drawable.flag_kr,
    "TH" to R.drawable.flag_th,
    "VN" to R.drawable.flag_vn,
    "MY" to R.drawable.flag_my,
    "ID" to R.drawable.flag_id,
    "IN" to R.drawable.flag_in,
    "AU" to R.drawable.flag_au,
    "NZ" to R.drawable.flag_nz,
    "MX" to R.drawable.flag_mx,
    "BR" to R.drawable.flag_br,
    "AR" to R.drawable.flag_ar,
    "ZA" to R.drawable.flag_za,
    "EG" to R.drawable.flag_eg,
)

@Composable
fun ServerIcon(
    profile: Profile,
    location: ServerLocation?,
    modifier: Modifier = Modifier,
    size: Dp = 38.dp,
) {
    val colors = Artisha.colors
    val flag = location?.let { FLAG_RESOURCES[it.countryCode] }
    if (flag != null) {
        val shape = RoundedCornerShape(size * 0.32f)
        Box(
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(colors.surfaceHigh)
                .border(1.dp, colors.outlineSoft, shape),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(flag),
                contentDescription = "Флаг: ${location.countryNameRu}",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = size * 0.14f)
                    .height(size * 0.58f)
                    .clip(RoundedCornerShape(size * 0.10f)),
            )
        }
    } else {
        ProtocolTile(profile = profile, modifier = modifier, size = size)
    }
}

@Composable
fun FlagImage(code: String?, modifier: Modifier = Modifier) {
    val flag = code?.let { FLAG_RESOURCES[it] }
    if (flag != null) {
        Image(
            painter = painterResource(flag),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.clip(RoundedCornerShape(3.dp)),
        )
    } else {
        Box(modifier.clip(RoundedCornerShape(3.dp)).background(Artisha.colors.surfaceHigh))
    }
}

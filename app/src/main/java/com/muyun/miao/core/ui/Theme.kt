package com.muyun.miao.core.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * 主题调色板（全新定义）。
 * 设计口径沿用「沐云杪」界面设计：晨雾浅色底、白玻璃、克制色彩；具体色值按新工程重新配平。
 * 四套主题只换背景与强调色，不改文字语义层级。
 */
data class MiaoPalette(
    val id: String,
    val name: String,
    val bgTop: Color,
    val bgBottom: Color,
    val primary: Color,
    val primaryDeep: Color,
    val accent: Color,
    val onPrimary: Color = Color.White,
    val text: Color = Color(0xFF1E232E),
    val textSub: Color = Color(0xFF566173),
    val textFaint: Color = Color(0xFF8B95A7),
    val surface: Color = Color.White,
    val glass: Color = Color(0xE8FFFFFF),
    val glassSoft: Color = Color(0xB8FFFFFF),
    val hairline: Color = Color(0x140B152D),
    val success: Color = Color(0xFF16A36A),
    val warning: Color = Color(0xFFD97706),
    val danger: Color = Color(0xFFE5484D),
)

object MiaoPalettes {
    val mist = MiaoPalette(
        id = "mist",
        name = "晨雾",
        bgTop = Color(0xFFF4F7FB),
        bgBottom = Color(0xFFE7EEF9),
        primary = Color(0xFF4F6BED),
        primaryDeep = Color(0xFF3A55D4),
        accent = Color(0xFF7AA2FF),
    )
    val jade = MiaoPalette(
        id = "jade",
        name = "松绿",
        bgTop = Color(0xFFF0F7F4),
        bgBottom = Color(0xFFDCEFE7),
        primary = Color(0xFF0F766E),
        primaryDeep = Color(0xFF0B5E57),
        accent = Color(0xFF2DD4BF),
    )
    val amber = MiaoPalette(
        id = "amber",
        name = "琥珀",
        bgTop = Color(0xFFFDF7EC),
        bgBottom = Color(0xFFF9E8CF),
        primary = Color(0xFFB45309),
        primaryDeep = Color(0xFF92400E),
        accent = Color(0xFFF59E0B),
    )
    val berry = MiaoPalette(
        id = "berry",
        name = "莓红",
        bgTop = Color(0xFFFDF1F5),
        bgBottom = Color(0xFFF8DCE6),
        primary = Color(0xFFBE123C),
        primaryDeep = Color(0xFF9F0F32),
        accent = Color(0xFFFB7185),
    )

    val all: List<MiaoPalette> = listOf(mist, jade, amber, berry)
    fun byId(id: String): MiaoPalette = all.firstOrNull { it.id == id } ?: mist
}

val LocalMiaoPalette = staticCompositionLocalOf { MiaoPalettes.mist }

object MiaoColors {
    val current: MiaoPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalMiaoPalette.current
}

@Composable
fun MiaoTheme(themeId: String, content: @Composable () -> Unit) {
    val palette = MiaoPalettes.byId(themeId)
    val scheme = lightColorScheme(
        primary = palette.primary,
        onPrimary = palette.onPrimary,
        secondary = palette.accent,
        background = palette.bgTop,
        surface = palette.surface,
        onSurface = palette.text,
        onSurfaceVariant = palette.textSub,
        outline = palette.hairline,
        error = palette.danger,
    )
    CompositionLocalProvider(LocalMiaoPalette provides palette) {
        MaterialTheme(colorScheme = scheme, typography = Typography(), content = content)
    }
}

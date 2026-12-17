package com.muyun.miao.core.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.muyun.miao.core.model.ImageThemeColors
import com.muyun.miao.core.model.WallpaperConfig
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * 主题调色板（重新配平）。
 * 参考 dsh-Go 的外观设计：明暗模式（浅/深/跟随系统）+ 多套配色预设 + 自定义主色；
 * 明暗只改变背景/表面/文字层级，不改变主色语义角色。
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
    val isDark: Boolean = false,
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
    val dusk = MiaoPalette(
        id = "dusk",
        name = "暮霞",
        bgTop = Color(0xFFF7F3FC),
        bgBottom = Color(0xFFECE3FA),
        primary = Color(0xFF7C5CE6),
        primaryDeep = Color(0xFF6446CC),
        accent = Color(0xFFB794F6),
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
    val graphite = MiaoPalette(
        id = "graphite",
        name = "石墨",
        bgTop = Color(0xFFF4F5F8),
        bgBottom = Color(0xFFE5E8F0),
        primary = Color(0xFF4B5563),
        primaryDeep = Color(0xFF374151),
        accent = Color(0xFF94A3B8),
    )

    val all: List<MiaoPalette> = listOf(mist, jade, dusk, amber, berry, graphite)

    fun byId(id: String): MiaoPalette = all.firstOrNull { it.id == id } ?: mist

    /** 为某个浅色配色生成对应深色版本（暗色背景/表面/文字，主色略提亮）。 */
    fun darkOf(light: MiaoPalette): MiaoPalette = light.copy(
        bgTop = lerp(Color(0xFF0E1320), light.primary, 0.10f),
        bgBottom = lerp(Color(0xFF090D16), light.primaryDeep, 0.12f),
        primary = lerp(light.primary, Color.White, 0.12f),
        primaryDeep = lerp(light.primaryDeep, Color.White, 0.05f),
        accent = lerp(light.accent, Color.White, 0.10f),
        text = Color(0xFFE9EDF6),
        textSub = Color(0xFFA9B4C8),
        textFaint = Color(0xFF728096),
        surface = Color(0xFF1A2230),
        glass = Color(0xE61B2331),
        glassSoft = Color(0xB81A2230),
        hairline = Color(0x26FFFFFF),
        success = Color(0xFF34D399),
        warning = Color(0xFFFBBF24),
        danger = Color(0xFFF87171),
        isDark = true,
    )

    /** 自定义主色配色：按主色派生渐变、背景微染与深层色。 */
    fun customOf(argb: Long, dark: Boolean): MiaoPalette {
        val seed = Color(argb.toInt())
        return if (dark) {
            val base = darkOf(mist)
            base.copy(
                id = "custom",
                name = "自定义",
                primary = lerp(seed, Color.White, 0.14f),
                primaryDeep = lerp(seed, Color.Black, 0.10f),
                accent = lerp(seed, Color.White, 0.38f),
                bgTop = lerp(Color(0xFF0E1320), seed, 0.10f),
                bgBottom = lerp(Color(0xFF090D16), seed, 0.08f),
            )
        } else {
            mist.copy(
                id = "custom",
                name = "自定义",
                primary = seed,
                primaryDeep = lerp(seed, Color.Black, 0.20f),
                accent = lerp(seed, Color.White, 0.35f),
                bgTop = lerp(Color(0xFFF5F7FB), seed, 0.06f),
                bgBottom = lerp(Color(0xFFEDF1F9), seed, 0.10f),
            )
        }
    }

    /** 图片主题配色：由图片提取的主色 / 强调色 / 渐变底色生成整套配色（浅/深自动派生）。 */
    fun imageOf(image: ImageThemeColors, dark: Boolean): MiaoPalette {
        val primary = Color(image.primary.toInt())
        val accent = Color(image.accent.toInt())
        val light = MiaoPalette(
            id = "image",
            name = "图片主题",
            bgTop = Color(image.bgTop.toInt()),
            bgBottom = Color(image.bgBottom.toInt()),
            primary = primary,
            primaryDeep = lerp(primary, Color.Black, 0.20f),
            accent = accent,
            surface = lerp(Color.White, primary, 0.03f),
            glass = lerp(Color.White, primary, 0.05f).copy(alpha = 0.92f),
            glassSoft = lerp(Color.White, primary, 0.05f).copy(alpha = 0.72f),
            hairline = lerp(Color(0xFF0B152D), primary, 0.12f).copy(alpha = 0.10f),
            isDark = false,
        )
        return if (dark) {
            val base = darkOf(light)
            base.copy(
                bgTop = lerp(Color(0xFF0E1320), primary, 0.16f),
                bgBottom = lerp(Color(0xFF090D16), primary, 0.14f),
                surface = lerp(Color(0xFF1A2230), primary, 0.06f),
                glass = lerp(Color(0xFF1B2331), primary, 0.08f).copy(alpha = 0.90f),
                glassSoft = lerp(Color(0xFF1A2230), primary, 0.06f).copy(alpha = 0.72f),
            )
        } else light
    }

    /** 解析主题：custom 自定义主色 / image 图片主题；其余按预设（可附加深色变体）。 */
    fun resolve(
        themeId: String,
        customColor: Long,
        dark: Boolean,
        imageTheme: ImageThemeColors? = null,
    ): MiaoPalette = when {
        themeId == "image" && imageTheme != null && imageTheme.active -> imageOf(imageTheme, dark)
        themeId == "custom" -> customOf(customColor, dark)
        else -> {
            val base = byId(themeId)
            if (dark) darkOf(base) else base
        }
    }
}

val LocalMiaoPalette = staticCompositionLocalOf { MiaoPalettes.mist }

/**
 * 当前应用主题快照（themeId, themeMode, customColor）：供 WindowManager 里的悬浮窗
 * ComposeView 复用与主界面同一套主题（对应 Aiqyll 的 AIEditorTheme 全局容器）。
 * 由 MiaoViewModel 在加载与切换主题时更新。
 */
object MiaoThemeState {
    val theme = MutableStateFlow(Triple("mist", "light", 0xFF4F6BEDL))
    /** 图片主题配色（悬浮窗等复用主界面主题时同步）。 */
    val imageTheme = MutableStateFlow(ImageThemeColors())
}

object MiaoColors {
    val current: MiaoPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalMiaoPalette.current
}

@Composable
fun MiaoTheme(
    themeId: String,
    themeMode: String = "light",
    customColor: Long = 0xFF4F6BEDL,
    wallpaper: WallpaperConfig = WallpaperConfig(),
    imageTheme: ImageThemeColors = ImageThemeColors(),
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        "dark" -> true
        "system" -> isSystemInDarkTheme()
        else -> false
    }
    val palette = MiaoPalettes.resolve(themeId, customColor, dark, imageTheme)
    val scheme = if (dark) {
        darkColorScheme(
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
    } else {
        lightColorScheme(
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
    }
    CompositionLocalProvider(
        LocalMiaoPalette provides palette,
        LocalWallpaper provides wallpaper,
    ) {
        MaterialTheme(colorScheme = scheme, typography = Typography(), content = content)
    }
}

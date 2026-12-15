package com.muyun.miao.core.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * 自绘矢量图标（全新实现）：
 * 只补 material-icons-core 没有的 5 个图标（星芒 / 麦克风 / 停止 / 上箭头 / 空心圆），
 * 避免引入体积较大的 extended 图标库。
 */
object MiaoIcons {

    /** 四角星芒（AI 标志）。 */
    val Spark: ImageVector by lazy {
        ImageVector.Builder(
            name = "MiaoSpark",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(11f, 2f)
                lineTo(13.3f, 8.7f)
                lineTo(20f, 11f)
                lineTo(13.3f, 13.3f)
                lineTo(11f, 20f)
                lineTo(8.7f, 13.3f)
                lineTo(2f, 11f)
                lineTo(8.7f, 8.7f)
                close()
            }
            path(fill = SolidColor(Color.Black)) {
                moveTo(19f, 2.5f)
                lineTo(19.9f, 5.1f)
                lineTo(22.5f, 6f)
                lineTo(19.9f, 6.9f)
                lineTo(19f, 9.5f)
                lineTo(18.1f, 6.9f)
                lineTo(15.5f, 6f)
                lineTo(18.1f, 5.1f)
                close()
            }
        }.build()
    }

    /** 麦克风。 */
    val Mic: ImageVector by lazy {
        ImageVector.Builder(
            name = "MiaoMic",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 14f)
                curveTo(13.66f, 14f, 15f, 12.66f, 15f, 11f)
                verticalLineTo(5f)
                curveTo(15f, 3.34f, 13.66f, 2f, 12f, 2f)
                reflectiveCurveTo(9f, 3.34f, 9f, 5f)
                verticalLineTo(11f)
                curveTo(9f, 12.66f, 10.34f, 14f, 12f, 14f)
                close()
                moveTo(17f, 11f)
                curveTo(17f, 13.76f, 14.76f, 16f, 12f, 16f)
                reflectiveCurveTo(7f, 13.76f, 7f, 11f)
                horizontalLineTo(5f)
                curveTo(5f, 14.53f, 7.61f, 17.43f, 11f, 17.92f)
                verticalLineTo(21f)
                horizontalLineTo(13f)
                verticalLineTo(17.92f)
                curveTo(16.39f, 17.43f, 19f, 14.53f, 19f, 11f)
                horizontalLineTo(17f)
                close()
            }
        }.build()
    }

    /** 停止（圆角方块）。 */
    val Stop: ImageVector by lazy {
        ImageVector.Builder(
            name = "MiaoStop",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(8f, 6f)
                horizontalLineTo(16f)
                curveTo(17.1f, 6f, 18f, 6.9f, 18f, 8f)
                verticalLineTo(16f)
                curveTo(18f, 17.1f, 17.1f, 18f, 16f, 18f)
                horizontalLineTo(8f)
                curveTo(6.9f, 18f, 6f, 17.1f, 6f, 16f)
                verticalLineTo(8f)
                curveTo(6f, 6.9f, 6.9f, 6f, 8f, 6f)
                close()
            }
        }.build()
    }

    /** 向上箭头（发送）。 */
    val ArrowUp: ImageVector by lazy {
        ImageVector.Builder(
            name = "MiaoArrowUp",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(11f, 20f)
                horizontalLineTo(13f)
                verticalLineTo(9.83f)
                lineTo(17.59f, 14.41f)
                lineTo(19f, 13f)
                lineTo(12f, 6f)
                lineTo(5f, 13f)
                lineTo(6.41f, 14.41f)
                lineTo(11f, 9.83f)
                close()
            }
        }.build()
    }

    /** 空心圆（未完成待办）。 */
    val CircleOutline: ImageVector by lazy {
        ImageVector.Builder(
            name = "MiaoCircleOutline",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd) {
                moveTo(12f, 2f)
                arcToRelative(10f, 10f, 0f, true, true, 0f, 20f)
                arcToRelative(10f, 10f, 0f, true, true, 0f, -20f)
                close()
                moveTo(12f, 4f)
                arcToRelative(8f, 8f, 0f, true, false, 0f, 16f)
                arcToRelative(8f, 8f, 0f, true, false, 0f, -16f)
                close()
            }
        }.build()
    }

    /** 层叠图标（抽屉头部「更多功能」入口，参考图 1 的分层键）。 */
    val Layers: ImageVector by lazy {
        ImageVector.Builder(
            name = "MiaoLayers",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 2.5f)
                lineTo(22f, 7.8f)
                lineTo(12f, 13.1f)
                lineTo(2f, 7.8f)
                close()
            }
            path(fill = SolidColor(Color.Black)) {
                moveTo(2f, 11.2f)
                lineTo(12f, 16.5f)
                lineTo(22f, 11.2f)
                lineTo(22f, 13.9f)
                lineTo(12f, 19.2f)
                lineTo(2f, 13.9f)
                close()
            }
            path(fill = SolidColor(Color.Black)) {
                moveTo(2f, 16.4f)
                lineTo(12f, 21.4f)
                lineTo(22f, 16.4f)
                lineTo(22f, 18.2f)
                lineTo(12f, 23.3f)
                lineTo(2f, 18.2f)
                close()
            }
        }.build()
    }

    /** 图钉（会话置顶）。 */
    val Pin: ImageVector by lazy {
        ImageVector.Builder(
            name = "MiaoPin",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(16f, 9f)
                verticalLineTo(4f)
                horizontalLineTo(17f)
                curveTo(17.55f, 4f, 18f, 3.55f, 18f, 3f)
                verticalLineTo(2f)
                curveTo(18f, 1.45f, 17.55f, 1f, 17f, 1f)
                horizontalLineTo(7f)
                curveTo(6.45f, 1f, 6f, 1.45f, 6f, 2f)
                verticalLineTo(3f)
                curveTo(6f, 3.55f, 6.45f, 4f, 7f, 4f)
                horizontalLineTo(8f)
                verticalLineTo(9f)
                curveTo(8f, 10.66f, 6.66f, 12f, 5f, 12f)
                verticalLineTo(14f)
                horizontalLineTo(10.97f)
                verticalLineTo(21f)
                lineTo(11.97f, 22f)
                lineTo(12.97f, 21f)
                verticalLineTo(14f)
                horizontalLineTo(19f)
                verticalLineTo(12f)
                curveTo(17.34f, 12f, 16f, 10.66f, 16f, 9f)
                close()
            }
        }.build()
    }

    /** 复制全文（两张叠放纸页）。 */
    val Copy: ImageVector by lazy {
        ImageVector.Builder(
            name = "MiaoCopy",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(16f, 1f)
                horizontalLineTo(4f)
                curveTo(2.9f, 1f, 2f, 1.9f, 2f, 3f)
                verticalLineTo(17f)
                horizontalLineTo(4f)
                verticalLineTo(3f)
                horizontalLineTo(16f)
                verticalLineTo(1f)
                close()
                moveTo(19f, 5f)
                horizontalLineTo(8f)
                curveTo(6.9f, 5f, 6f, 5.9f, 6f, 7f)
                verticalLineTo(21f)
                curveTo(6f, 22.1f, 6.9f, 23f, 8f, 23f)
                horizontalLineTo(19f)
                curveTo(20.1f, 23f, 21f, 22.1f, 21f, 21f)
                verticalLineTo(7f)
                curveTo(21f, 5.9f, 20.1f, 5f, 19f, 5f)
                close()
                moveTo(19f, 21f)
                horizontalLineTo(8f)
                verticalLineTo(7f)
                horizontalLineTo(19f)
                verticalLineTo(21f)
                close()
            }
        }.build()
    }

    /** 图片（自定义背景图入口 / 添加图片）。 */
    val Image: ImageVector by lazy {
        ImageVector.Builder(
            name = "MiaoImage",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(21f, 19f)
                verticalLineTo(5f)
                curveTo(21f, 3.9f, 20.1f, 3f, 19f, 3f)
                horizontalLineTo(5f)
                curveTo(3.9f, 3f, 3f, 3.9f, 3f, 5f)
                verticalLineTo(19f)
                curveTo(3f, 20.1f, 3.9f, 21f, 5f, 21f)
                horizontalLineTo(19f)
                curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f)
                close()
                moveTo(8.5f, 13.5f)
                lineTo(11f, 16.51f)
                lineTo(14.5f, 12f)
                lineTo(19f, 18f)
                horizontalLineTo(5f)
                lineTo(8.5f, 13.5f)
                close()
            }
        }.build()
    }

    /** 四宫格图标（「更多功能」行，参考图 2/5 底部卡片）。 */
    val Grid: ImageVector by lazy {
        ImageVector.Builder(
            name = "MiaoGrid",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(4f, 4f)
                horizontalLineTo(10.5f)
                verticalLineTo(10.5f)
                horizontalLineTo(4f)
                close()
                moveTo(13.5f, 4f)
                horizontalLineTo(20f)
                verticalLineTo(10.5f)
                horizontalLineTo(13.5f)
                close()
                moveTo(4f, 13.5f)
                horizontalLineTo(10.5f)
                verticalLineTo(20f)
                horizontalLineTo(4f)
                close()
                moveTo(13.5f, 13.5f)
                horizontalLineTo(20f)
                verticalLineTo(20f)
                horizontalLineTo(13.5f)
                close()
            }
        }.build()
    }
}

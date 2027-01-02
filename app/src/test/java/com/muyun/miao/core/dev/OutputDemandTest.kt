package com.muyun.miao.core.dev

import com.muyun.miao.core.model.ChatMessage
import com.muyun.miao.core.model.Conversation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.5.5：产出文件按用户需求形态过滤（要 APK 只显示 APK，不混入 Java/说明等非交付文件）。 */
class OutputDemandTest {

    private fun f(rel: String) = DevFile(
        filePath = "/ws/$rel",
        name = rel.substringAfterLast('/'),
        relPath = rel,
        category = "other",
        size = 10L,
        lastModified = 1L,
    )

    @Test fun infers_requested_kind_from_user_text() {
        assertEquals(WorkspaceGrouping.KEY_APK, OutputDemand.requestedKind("帮我开发一个安卓 APP 并打包成 APK"))
        assertEquals(WorkspaceGrouping.KEY_APK, OutputDemand.requestedKind("做一个记账安装包"))
        assertEquals(WorkspaceGrouping.KEY_HTML, OutputDemand.requestedKind("做一个网页版计算器"))
        assertEquals(WorkspaceGrouping.KEY_HTML, OutputDemand.requestedKind("帮我写个 index.html 落地页"))
        assertEquals(WorkspaceGrouping.KEY_DOC, OutputDemand.requestedKind("写一份市场调研报告"))
        assertEquals(WorkspaceGrouping.KEY_IMAGE, OutputDemand.requestedKind("设计一个 logo 海报"))
        assertEquals(WorkspaceGrouping.KEY_DATA, OutputDemand.requestedKind("整理成 Excel 表格"))
        assertEquals(WorkspaceGrouping.KEY_CODE, OutputDemand.requestedKind("给我一段 python 脚本源码"))
        assertEquals(null, OutputDemand.requestedKind("你好"))
    }

    @Test fun maps_project_slug_to_requested_kind_from_latest_conversation() {
        fun conv(id: Long, slug: String?, text: String, updatedAt: Long) = Conversation(
            id = id,
            projectSlug = slug,
            projectDir = if (slug != null) "projects/$slug/" else "",
            updatedAt = updatedAt,
            messages = listOf(ChatMessage(id = id * 10, role = "user", content = text)),
        )
        val convs = listOf(
            conv(1, "demo", "做一个网页", 100L),
            conv(2, "demo", "改成安卓 APP 打包 apk", 200L),
            conv(3, "plain", "随便聊聊", 300L),
            conv(4, null, "做个 app", 400L),
        )
        val wanted = OutputDemand.wantedKindByProject(convs)
        assertEquals(WorkspaceGrouping.KEY_APK, wanted["demo"])
        // 最新会话推断不出类型 → 继续看更早会话；未绑定项目/无 slug 不入表
        assertEquals(null, wanted["plain"])
        assertEquals(1, wanted.size)
    }

    @Test fun filters_out_non_requested_files_for_project_with_demand() {
        val files = listOf(
            f("projects/demo/app-debug.apk"),
            f("projects/demo/src/MainActivity.java"),
            f("projects/demo/README.md"),
            f("projects/demo/build/apk/app-debug.apk"),
            f("projects/web/index.html"),
            f("projects/web/main.js"),
            f("应用/misc.apk"),
            f("应用/notes.md"),
        )
        val wanted = mapOf("demo" to WorkspaceGrouping.KEY_APK, "web" to WorkspaceGrouping.KEY_HTML)
        val visible = OutputDemand.filterForDemand(files, wanted)
        assertEquals(
            listOf(
                "projects/demo/app-debug.apk",
                "projects/demo/build/apk/app-debug.apk",
                "projects/web/index.html",
                // 散文件无项目需求映射 → 不误隐藏
                "应用/misc.apk",
                "应用/notes.md",
            ),
            visible.map { it.relPath },
        )
        assertEquals(3, OutputDemand.hiddenCount(files, wanted))
        // 没有需求时不过滤
        assertEquals(files.size, OutputDemand.filterForDemand(files, emptyMap()).size)
        assertTrue(wanted.isNotEmpty())
    }
}

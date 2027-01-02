package com.muyun.miao.core.dev

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.5.4：产出文件页按项目 + 文件类型分组（APK 与 APK 一起、HTML 与 HTML 一起，不混排）。 */
class WorkspaceGroupingTest {

    private fun f(rel: String, mtime: Long = 1_000L) = DevFile(
        filePath = "F:/root/$rel",
        name = rel.substringAfterLast('/'),
        relPath = rel,
        category = "other",
        size = 100L,
        lastModified = mtime,
    )

    @Test fun groups_by_project_then_by_type() {
        val files = listOf(
            f("projects/demo/app-debug.apk", 300),
            f("projects/demo/index.html", 200),
            f("projects/demo/README.md", 100),
            f("projects/demo/src/Main.java", 150),
            f("projects/other/tool.apk", 400),
            f("projects/other/page.htm", 250),
            f("应用/standalone.html", 500),
            f("应用/sample.apk", 450),
        )
        val groups = WorkspaceGrouping.group(files)
        // 项目按最近修改倒序：standalone? 不，散文件组排最后；other(400) 在 demo(300) 前
        assertEquals(listOf("project:other", "project:demo", "other"), groups.map { it.key })

        val demo = groups.first { it.key == "project:demo" }
        assertEquals("demo", demo.title)
        assertEquals("projects/demo", demo.subtitle)
        // 组内类型顺序：APK → 网页 → 文档 → 源码
        assertEquals(listOf("apk", "html", "doc", "code"), demo.typeGroups.map { it.key })
        assertTrue(demo.typeGroups.first { it.key == "apk" }.files.single().relPath.endsWith("app-debug.apk"))
        assertTrue(demo.typeGroups.first { it.key == "html" }.files.single().relPath.endsWith("index.html"))

        // 散文件组：apk 与 html 各自成组，不再混在一个列表
        val scattered = groups.first { it.key == "other" }
        assertEquals(listOf("apk", "html"), scattered.typeGroups.map { it.key })
        assertEquals("应用/sample.apk", scattered.typeGroups[0].files.single().relPath)
        assertEquals("应用/standalone.html", scattered.typeGroups[1].files.single().relPath)
    }

    @Test fun type_filter_keeps_only_that_type() {
        val files = listOf(
            f("projects/demo/a.apk"),
            f("projects/demo/b.html"),
            f("projects/other/c.apk"),
        )
        val apks = WorkspaceGrouping.group(files, WorkspaceGrouping.KEY_APK)
        assertEquals(2, apks.sumOf { it.files.size })
        assertTrue(apks.all { g -> g.typeGroups.single().key == "apk" })
        val counts = WorkspaceGrouping.typeCounts(files)
        assertEquals(3, counts[WorkspaceGrouping.FILTER_ALL])
        assertEquals(2, counts[WorkspaceGrouping.KEY_APK])
        assertEquals(1, counts[WorkspaceGrouping.KEY_HTML])
    }

    @Test fun classifies_extensions_into_expected_types() {
        assertEquals(WorkspaceGrouping.KEY_APK, WorkspaceGrouping.typeKeyForName("app-debug.apk"))
        assertEquals(WorkspaceGrouping.KEY_HTML, WorkspaceGrouping.typeKeyForName("index.HTML"))
        assertEquals(WorkspaceGrouping.KEY_DOC, WorkspaceGrouping.typeKeyForName("report.md"))
        assertEquals(WorkspaceGrouping.KEY_IMAGE, WorkspaceGrouping.typeKeyForName("shot.png"))
        assertEquals(WorkspaceGrouping.KEY_CODE, WorkspaceGrouping.typeKeyForName("Main.java"))
        assertEquals(WorkspaceGrouping.KEY_ARCHIVE, WorkspaceGrouping.typeKeyForName("src.zip"))
        assertEquals(WorkspaceGrouping.KEY_OTHER, WorkspaceGrouping.typeKeyForName("unknown.xyz"))
        assertEquals("demo", WorkspaceGrouping.projectSlugOf("projects/demo/src/a.kt"))
        assertEquals("", WorkspaceGrouping.projectSlugOf("应用/a.html"))
    }
}

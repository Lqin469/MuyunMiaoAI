package com.muyun.miao.core.ai

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.5.0：内置交付工具（deliver）清单解析、形态校验与路径规整。 */
class DeliveryManifestTest {

    @Test fun parses_files_array_summary_and_kind() {
        val args = JSONObject()
            .put("files", JSONArray().put("projects/demo/app-debug.apk"))
            .put("summary", "已打包可安装 APK")
            .put("kind", "APK")
        val m = DeliveryManifest.parse(args)
        assertEquals(listOf("projects/demo/app-debug.apk"), m.files)
        assertEquals("已打包可安装 APK", m.summary)
        assertEquals("apk", m.kind)
    }

    @Test fun parses_string_files_and_falls_back_to_path() {
        val m1 = DeliveryManifest.parse(JSONObject().put("files", "a/app-debug.apk, a/README.md"))
        assertEquals(listOf("a/app-debug.apk", "a/README.md"), m1.files)
        assertEquals("auto", m1.kind)
        val m2 = DeliveryManifest.parse(JSONObject().put("path", "index.html"))
        assertEquals(listOf("index.html"), m2.files)
    }

    @Test fun rejects_empty_files_and_apk_request_without_apk() {
        val empty = DeliveryManifest.validate(DeliveryManifest.Parsed(emptyList(), "", "auto"), "开发一个记账 APP")
        assertTrue(empty.isNotEmpty())

        val srcOnly = DeliveryManifest.Parsed(listOf("src/MainActivity.java", "README.md"), "", "auto")
        val issues = DeliveryManifest.validate(srcOnly, "帮我开发一个安卓 APP 并打包成 apk")
        assertTrue(issues.any { it.contains(".apk") })

        val ok = DeliveryManifest.Parsed(listOf("projects/demo/app-debug.apk"), "", "auto")
        assertTrue(DeliveryManifest.validate(ok, "帮我开发一个安卓 APP 并打包成 apk").isEmpty())
    }

    @Test fun web_request_requires_html() {
        val bad = DeliveryManifest.Parsed(listOf("main.js"), "", "web")
        assertTrue(DeliveryManifest.validate(bad, "做一个网页版计算器").isNotEmpty())
        val good = DeliveryManifest.Parsed(listOf("index.html"), "", "web")
        assertTrue(DeliveryManifest.validate(good, "做一个网页版计算器").isEmpty())
    }

    @Test fun candidate_rels_strips_host_and_container_prefixes() {
        val root = "/storage/emulated/0/Mychangwu"
        assertEquals(
            listOf("projects/demo/app-debug.apk"),
            DeliveryManifest.candidateRels("/storage/emulated/0/Mychangwu/projects/demo/app-debug.apk", root, null),
        )
        assertEquals(
            listOf("projects/demo/app-debug.apk"),
            DeliveryManifest.candidateRels("/root/workspace/projects/demo/app-debug.apk", root, null),
        )
        // 相对项目根的写法同时给出项目相对与工作区相对候选
        val base = "$root/projects/demo"
        val cands = DeliveryManifest.candidateRels("app-debug.apk", root, base)
        assertTrue(cands.contains("projects/demo/app-debug.apk"))
        assertTrue(cands.contains("app-debug.apk"))
        // 绝对宿主路径（非 Mychangwu 前缀）也按 root 前缀剥离
        val cands2 = DeliveryManifest.candidateRels("$root/projects/demo/build/x.apk", root, "$root/projects/demo")
        assertTrue(cands2.contains("projects/demo/build/x.apk"))
    }

    @Test fun success_message_lists_delivered_files() {
        val m = DeliveryManifest.Parsed(listOf("projects/demo/app-debug.apk"), "可安装包", "apk")
        val msg = DeliveryManifest.successMessage(m, listOf("projects/demo/app-debug.apk"), listOf("projects/demo/src/A.java"))
        assertTrue(msg.contains("已交付 1 个文件"))
        assertTrue(msg.contains("projects/demo/app-debug.apk"))
        assertTrue(msg.contains("交付说明：可安装包"))
        assertTrue(msg.contains("未作为交付物展示"))
        assertFalse(msg.contains("已交付 2 个文件"))
    }
}

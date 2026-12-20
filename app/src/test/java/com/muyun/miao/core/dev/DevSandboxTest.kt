package com.muyun.miao.core.dev

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import org.json.JSONObject

/** 工具解析与路径防护单元测试（v0.1.60，审计问题 13）。 */
class DevSandboxTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun parseCalls_parsesSingleDevCallBlock() {
        val text = "先看看文件。\n<<<DEV_CALL>>>\n{\"tool\":\"read_file\",\"path\":\"a.txt\"}\n<<<END_DEV_CALL>>>"
        val calls = DevSandbox.parseCalls(text)
        assertEquals(1, calls.size)
        assertEquals("read_file", calls[0].tool)
        assertEquals("a.txt", calls[0].args.optString("path"))
    }

    @Test
    fun parseCalls_handlesMalformedMarkerVariants() {
        // 斜杠闭合、大小写、多余尖括号均应兼容
        val text = "<<<DEV_CALL>>>\n{\"tool\":\"list_files\"}\n<<</END_DEV_CALL>>>"
        val calls = DevSandbox.parseCalls(text)
        assertEquals(1, calls.size)
        assertEquals("list_files", calls[0].tool)
    }

    @Test
    fun parseCalls_returnsEmptyForPlainText() {
        assertTrue(DevSandbox.parseCalls("普通回复，没有调用工具").isEmpty())
    }

    @Test
    fun resolveExisting_blocksPathTraversal() {
        val root = tmp.newFolder("root")
        File(root, "a.txt").writeText("hello")
        assertNotNull(DevSandbox.resolveExisting(root, "a.txt", ""))
        assertNull(DevSandbox.resolveExisting(root, "../outside.txt", ""))
        assertNull(DevSandbox.resolveExisting(root, "..\\outside.txt", ""))
        assertNull(DevSandbox.resolveExisting(root, "/etc/passwd", ""))
    }

    @Test
    fun joinPrelude_separatesIfBlockFromCommandWithNewline() {
        // v0.1.78 回归：android prelude 以 fi 结尾，直接拼命令会变成 `fi echo ...` → sh 语法错误
        val prelude = "if [ ! -f /tmp/x ]; then :; fi "
        val joined = DevEnvironment.joinPrelude(prelude, "echo ready")
        assertEquals("if [ ! -f /tmp/x ]; then :; fi\necho ready", joined)
        assertEquals("echo ready", DevEnvironment.joinPrelude("", "echo ready"))
    }

    @Test
    fun timeoutAdvice_givesActionableNextSteps() {
        // v0.1.79 回归（体检测试报告 B2）：超时提示必须带省时写法与 timeout_sec，避免模型原样重试慢命令
        val reverse = DevEnvironment.timeoutAdvice("reverse", 1200)
        assertTrue(reverse.contains("1200s"))
        assertTrue(reverse.contains("/tmp"))
        assertTrue(reverse.contains("timeout_sec"))
        assertTrue(DevEnvironment.timeoutAdvice("android", 1800).contains("timeout_sec"))
    }

    @Test
    fun resolveTarget_preservesExplicitCategoryInProjectMode() {
        // v0.1.81 回归（自检第三轮 P2-A）：run 重定向写 其他/.../run_probe.txt 不能被改归到 文档/
        val root = tmp.newFolder("ws")
        val target = DevWorkspace.resolveTarget(root, "其他/自检一次开发环境/测试调试/run_probe.txt", "自检一次开发环境")
        assertNotNull(target)
        assertEquals("其他/自检一次开发环境/测试调试/run_probe.txt", DevWorkspace.relPathOf(root, target!!))

        // 未显式分类时仍按扩展名归类 + 项目目录
        val plain = DevWorkspace.resolveTarget(root, "index.html", "demo")
        assertNotNull(plain)
        assertEquals("应用/demo/index.html", DevWorkspace.relPathOf(root, plain!!))
    }

    @Test
    fun listFiles_andListFilesInDir_supportDeepAndArbitraryDirs() {
        // v0.1.81 回归（自检第三轮 P2-B）：深层项目文件与任意顶层目录（如 截图）都能列出，未知分类明确报错
        val root = tmp.newFolder("ws2")
        val deep = File(root, "代码/demo/src/main/java/com/muyun/Main.kt")
        deep.parentFile!!.mkdirs()
        deep.writeText("class Main")
        val shot = File(root, "截图/shot.png")
        shot.parentFile!!.mkdirs()
        shot.writeText("png")

        assertEquals(1, DevWorkspace.listFiles(root, "code").size)
        val shots = DevWorkspace.listFilesInDir(root, "截图")
        assertNotNull(shots)
        assertEquals("截图/shot.png", shots!!.single().relPath)
        assertNull(DevWorkspace.listFilesInDir(root, "不存在的分类"))

        val ok = DevSandbox.execute(root, DevCall("list_files", JSONObject().put("category", "截图")))
        assertTrue(ok.ok)
        assertTrue(ok.output.contains("截图/shot.png"))
        val unknown = DevSandbox.execute(root, DevCall("list_files", JSONObject().put("category", "不存在的分类")))
        assertTrue(!unknown.ok)
        assertTrue(unknown.output.contains("未知分类或目录"))
    }
}

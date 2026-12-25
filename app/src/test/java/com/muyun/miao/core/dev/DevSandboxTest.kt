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
    fun parseCalls_acceptsPlainInvokeWithoutDsmlWrapper() {
        // v0.2.01 回归：线上模型直接输出裸 <invoke name=...> 标签（无 DSML 前缀），必须解析执行并从正文剥离
        val text = "<invoke name=\"env_call\">\n<parameter name=\"name\">compile</parameter>\n<parameter name=\"command\">ls</parameter>\n</invoke>"
        val calls = DevSandbox.parseCalls(text)
        assertEquals(1, calls.size)
        assertEquals("env_call", calls[0].tool)
        assertEquals("compile", calls[0].args.optString("name"))
        assertEquals("ls", calls[0].args.optString("command"))
        assertTrue(DevSandbox.stripCalls(text).isBlank())
        assertTrue(!DevSandbox.hasUnfinishedCall(text))
    }

    @Test
    fun parseCalls_plainInvokeMissingNameStillParsed() {
        val text = "<invoke name=\"env_call\"><parameter name=\"command\">pwd</parameter></invoke>"
        val calls = DevSandbox.parseCalls(text)
        assertEquals(1, calls.size)
        assertEquals("env_call", calls[0].tool)
        assertEquals("", calls[0].args.optString("name"))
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

    @Test
    fun searchFiles_totalHitsStableRegardlessOfLimit() {
        // v0.1.82（第四轮 P3-N1）：limit 只控制展示条数，总命中数与扫描文件数不随 limit 变化
        val root = tmp.newFolder("ws3")
        File(root, "文档/a.md").apply { parentFile!!.mkdirs(); writeText("自检 needle one\n自检 needle two") }
        File(root, "文档/b.md").apply { writeText("自检 needle three") }
        val lowLimit = DevSandbox.execute(root, DevCall("search_files", JSONObject().put("query", "自检").put("limit", 1)))
        val highLimit = DevSandbox.execute(root, DevCall("search_files", JSONObject().put("query", "自检").put("limit", 40)))
        assertTrue(lowLimit.ok && highLimit.ok)
        assertTrue(lowLimit.output.contains("共命中 3 处"))
        assertTrue(highLimit.output.contains("共命中 3 处"))
        assertTrue(lowLimit.output.contains("扫描 2 个文本文件"))
        assertTrue(highLimit.output.contains("扫描 2 个文本文件"))
        // 展示条数受 limit 限制：lowLimit 只展示 1 条
        assertTrue(lowLimit.output.contains("显示前 1 条"))
        assertTrue(highLimit.output.contains("显示前 3 条"))
    }

    @Test
    fun cleanupStaleStaging_removesOnlyOldAutoCopies() {
        // v0.1.82（第四轮 P3-N2）：只清理应用自动中转的过期 auto_* 副本，不碰用户文件与新鲜副本
        val root = tmp.newFolder("ws4")
        val dir = File(root, "其他/临时分析").apply { mkdirs() }
        val oldAuto = File(dir, "auto_old_app.apk").apply { writeText("old"); setLastModified(System.currentTimeMillis() - 48L * 3600 * 1000) }
        val freshAuto = File(dir, "auto_new_app.apk").apply { writeText("new") }
        val userFile = File(dir, "user.apk").apply { writeText("user"); setLastModified(System.currentTimeMillis() - 48L * 3600 * 1000) }
        assertEquals(1, DevWorkspace.cleanupStaleStaging(root))
        assertTrue(!oldAuto.exists())
        assertTrue(freshAuto.exists())
        assertTrue(userFile.exists())
        assertTrue(DevWorkspace.cleanupStaleStaging(root) == 0)
    }

    @Test
    fun writeFile_markdownWithHeadingAndEllipsis_isNotWarned() {
        // v0.1.85：md 文档里的 `# 其余问题`、代码块 `// ...`、结尾省略号是正常内容，
        // 不能被判为「未写完」——否则交付校验会拦截，md 等文档无法挂到交付卡片
        val root = tmp.newFolder("ws_md")
        val content = "# 自检报告\n\n## 其余问题\n\n- 示例…\n\n```kotlin\n// ...\n```\n\n后续继续观察…"
        val res = DevSandbox.execute(
            root,
            DevCall("write_file", JSONObject().put("path", "自检报告.md").put("project", "自检测试").put("content", content)),
        )
        assertTrue(res.ok)
        assertTrue(res.files.any { it.endsWith("自检报告.md") })
        assertTrue(res.warnings.isEmpty())

        // 代码文件仍保留省略占位告警（不放松真正的半成品检测）
        val code = DevSandbox.execute(
            root,
            DevCall("write_file", JSONObject().put("path", "main.kt").put("project", "自检测试").put("content", "fun main() {\n// ...\n}")),
        )
        assertTrue(code.ok)
        assertTrue(code.warnings.any { it.contains("省略") })
    }
    @Test
    fun parseCalls_acceptsBuiltinEnvCallSelfClosingTag() {
        // v0.2.02 回归：模型直接输出 <BUILTIN_ENV_CALL name="..." command="..." />（属性跨行、命令含引号与 > 重定向）
        val text = "先看项目状态。\n<" + "BUILTIN_ENV_CALL name=\"lite\"\ncommand=\"cd /root/workspace && echo '=== java ===' && find . -name '*.java' 2>/dev/null | head -20\" />"
        val calls = DevSandbox.parseCalls(text)
        assertEquals(1, calls.size)
        assertEquals("env_call", calls[0].tool)
        assertEquals("lite", calls[0].args.optString("name"))
        assertTrue(calls[0].args.optString("command").contains("find . -name '*.java'"))
        assertTrue(DevSandbox.stripCalls(text).trim() == "先看项目状态。")
        assertTrue(!DevSandbox.hasUnfinishedCall(text))
    }

    @Test
    fun parseCalls_builtinEnvCallUnclosedIsUnfinished() {
        val text = "<" + "BUILTIN_ENV_CALL name=\"lite\" command=\"pwd\""
        assertTrue(DevSandbox.hasUnfinishedCall(text))
        assertTrue(DevSandbox.stripStreamingCalls(text).isBlank())
    }

    @Test
    fun parseCalls_resolvesDevCallPlaceholderWithEnvCallAction() {
        // v0.2.02 回归：截图中的「不存在占位工具 dev_call」——action=env_call + env 参数应纠偏为真实调用
        val text = "<<<DEV_CALL>>>\n{\"tool\":\"dev_call\",\"action\":\"env_call\",\"name\":\"lite\",\"command\":\"ls -la\"}\n<<<END_DEV_CALL>>>"
        val calls = DevSandbox.parseCalls(text)
        assertEquals(1, calls.size)
        assertEquals("env_call", calls[0].tool)
        assertEquals("lite", calls[0].args.optString("name"))
    }
}

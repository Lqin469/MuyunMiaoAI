package com.muyun.miao.core.dev

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** v0.1.88：验证 AXML 解析器能正确解析 aapt2 生成的真实二进制 Manifest（属性名/类型/取值）。 */
class ApkInspectorAxmlTest {

    private fun apkWith(manifestBytes: ByteArray): File {
        val file = Files.createTempFile("muyun-axml-", ".apk").toFile()
        ZipOutputStream(file.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("AndroidManifest.xml"))
            zip.write(manifestBytes)
            zip.closeEntry()
        }
        file.deleteOnExit()
        return file
    }

    private fun sampleManifest(): ByteArray {
        val stream = javaClass.classLoader!!.getResourceAsStream("axml/sample_manifest.bin")
            ?: error("缺少测试 fixture axml/sample_manifest.bin")
        return stream.use { it.readBytes() }
    }

    @Test
    fun parsesAapt2BinaryManifestWithAttributeNamesAndValues() {
        val dump = ApkInspector.axmlDump(apkWith(sampleManifest()))
        // 根元素与非 android 命名空间属性
        assertTrue(dump.contains("<manifest"))
        assertTrue(dump.contains("package=\"com.example.hello\""))
        // aapt2 把属性名置空，需通过 resource map 映射回 android:* 名称
        assertTrue(dump.contains("android:minSdkVersion=\"26\""))
        assertTrue(dump.contains("android:targetSdkVersion=\"33\""))
        assertTrue(dump.contains("android:exported=\"true\""))
        assertTrue(dump.contains("android:name=\".MainActivity\""))
        // UTF-16 字符串池里的中文 label 与引用类型
        assertTrue(dump.contains("android:label=\"测试应用\""))
        assertTrue(dump.contains("android:theme=\"@0x01030241\""))
        assertTrue(dump.contains("android:name=\"android.permission.INTERNET\""))
    }

    @Test
    fun reportsDiagnosticsForMalformedManifestInsteadOfCrashing() {
        val broken = byteArrayOf(0x03, 0x00, 0x08, 0x00, 0x20, 0x00, 0x00, 0x00, 0x01, 0x00, 0x08, 0x00, 0x7f, 0x7f, 0x7f, 0x7f)
        val dump = ApkInspector.axmlDump(apkWith(broken))
        assertTrue(dump.contains("AXML 结构诊断") || dump.contains("未解析到任何元素节点"))
    }
}

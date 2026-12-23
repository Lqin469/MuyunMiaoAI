package com.muyun.miao.core.ai

import com.muyun.miao.core.model.Note
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.1.88：本地轻量 RAG（BM25 + 字符 n-gram 哈希向量）检索回归。 */
class KnowledgeRetrieverTest {
    private fun note(id: Long, title: String, body: String, tag: String = "知识", pinned: Boolean = false, at: Long = 1_700_000_000_000L + id) =
        Note(id = id, title = title, body = body, tag = tag, pinned = pinned, updatedAt = at)

    @Test
    fun ranksKeywordRelevantNoteFirst() {
        val notes = listOf(
            note(1, "周末计划", "去公园散步，晚上看电影。", tag = "生活"),
            note(2, "apk 构建流程", "使用 aapt2 link 生成二进制 Manifest，d8 转换 dex，apksigner 签名。", tag = "开发"),
            note(3, "咖啡食谱", "手冲咖啡水温 92 度，研磨度中细。", tag = "生活"),
        )
        val picked = KnowledgeRetriever.select(notes, "怎么用 aapt2 和 apksigner 构建 APK", 2)
        assertTrue(picked.isNotEmpty())
        assertEquals(2L, picked.first().id)
    }

    @Test
    fun chineseQueryMatchesWithoutWhitespace() {
        val notes = listOf(
            note(1, "旅行清单", "带护照、充电宝和转换插头。", tag = "出行"),
            note(2, "mysql 索引", "联合索引遵循最左前缀原则，避免索引失效。", tag = "数据库"),
        )
        val picked = KnowledgeRetriever.select(notes, "联合索引最左前缀是什么", 1)
        assertEquals(2L, picked.single().id)
    }

    @Test
    fun pinnedNotesStayAheadOfRelevantOnes() {
        val notes = listOf(
            note(1, "普通笔记", "关于 Gson 解析 JSON 的记录", tag = "开发"),
            note(2, "Gson 解析注意事项", "Gson 字段名不一致时使用 SerializedName 注解。", tag = "开发"),
            note(3, "置顶约定", "回答时先给结论再给步骤。", tag = "偏好", pinned = true),
        )
        val picked = KnowledgeRetriever.select(notes, "Gson JSON 解析需要注意什么", 3)
        assertEquals(3L, picked.first().id)
        assertEquals(2L, picked[1].id)
    }

    @Test
    fun emptyQueryReturnsPinnedThenRecent() {
        val notes = listOf(
            note(1, "旧笔记", "内容 A", at = 1000L),
            note(2, "新笔记", "内容 B", at = 2000L),
            note(3, "置顶旧笔记", "内容 C", pinned = true, at = 500L),
        )
        val picked = KnowledgeRetriever.select(notes, "", 3)
        assertEquals(listOf(3L, 2L, 1L), picked.map { it.id })
    }

    @Test
    fun limitIsRespectedAndScoresAreFinite() {
        val notes = (1..20).map { note(it.toLong(), "标题 $it", "正文内容 $it 构建 APK 调试", tag = "开发") }
        val picked = KnowledgeRetriever.select(notes, "构建 APK 调试", 5)
        assertEquals(5, picked.size)
        val scored = KnowledgeRetriever.score(notes, "构建 APK 调试")
        assertTrue(scored.all { it.score.isFinite() && it.lexical >= 0.0 && it.vector >= -1.0001 && it.vector <= 1.0001 })
    }

    @Test
    fun unrelatedQueryStillReturnsSomethingDeterministic() {
        val notes = listOf(
            note(1, "笔记一", "苹果香蕉"),
            note(2, "笔记二", "铅笔橡皮"),
        )
        val picked = KnowledgeRetriever.select(notes, "量子纠缠", 2)
        assertEquals(2, picked.size)
        assertEquals(picked.map { it.id }, KnowledgeRetriever.select(notes, "量子纠缠", 2).map { it.id })
    }
}

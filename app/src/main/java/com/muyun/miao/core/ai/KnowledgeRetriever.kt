package com.muyun.miao.core.ai

import com.muyun.miao.core.model.Note
import kotlin.math.exp
import kotlin.math.ln

/**
 * v0.1.88：本地轻量 RAG 检索（零依赖、离线、不调用远程模型）。
 *
 * 对知识库条目做「BM25 词项匹配 + 字符 n-gram 哈希向量余弦」混合打分：
 * - BM25 负责精确关键词（英文/数字词、中文单字/二元组）；
 * - 字符 2-gram 哈希向量（256 维、L2 归一化）兜底模糊/相关表达，等价于最朴素的词袋向量检索；
 * - 置顶条目排最前（置顶内部仍按相关度），其余按相关度 + 轻微时效加权。
 *
 * 局限（如实说明）：这是词面/子串级检索，不是神经网络语义嵌入；跨同义词的语义召回仍有限，
 * 但比原「按查询分词计数 then updatedAt」更稳定，且完全离线可复现。后续接入本地 embedding 模型时
 * 只需替换 [vectorOf] 计算即可。
 */
object KnowledgeRetriever {
    private const val DIM = 256
    private const val K1 = 1.2
    private const val B = 0.75
    private const val BM25_WEIGHT = 0.65
    private const val VECTOR_WEIGHT = 4.0
    private const val RECENCY_WEIGHT = 0.08

    data class Scored(val note: Note, val score: Double, val lexical: Double, val vector: Double)

    /** 选出要注入系统提示的知识库条目：置顶优先，其余按相关度降序；[limit] 为最多返回条数。 */
    fun select(notes: List<Note>, query: String, limit: Int = 12): List<Note> =
        rank(notes, query).map { it.note }.take(limit.coerceAtLeast(0))

    /** 返回按最终展示顺序排列的全部条目及分项分数（供测试/调试）。 */
    fun score(notes: List<Note>, query: String): List<Scored> = rank(notes, query)

    private fun rank(notes: List<Note>, query: String): List<Scored> {
        if (notes.isEmpty()) return emptyList()
        val q = query.trim()
        if (q.isBlank()) {
            return notes.sortedWith(
                compareByDescending<Note> { it.pinned }.thenByDescending { it.updatedAt },
            ).map { Scored(it, 0.0, 0.0, 0.0) }
        }
        val docs = notes.map { docText(it) }
        val tokenized = docs.map { tokenize(it) }
        val n = docs.size
        val df = HashMap<String, Int>()
        tokenized.forEach { toks -> toks.toSet().forEach { t -> df[t] = (df[t] ?: 0) + 1 } }
        val avgLen = (tokenized.sumOf { it.size }.toDouble() / n.coerceAtLeast(1)).coerceAtLeast(1.0)
        val qTokens = tokenize(q).distinct()
        val qVec = vectorOf(q)
        val now = System.currentTimeMillis()
        val scored = notes.mapIndexed { i, note ->
            val toks = tokenized[i]
            val tf = HashMap<String, Int>()
            toks.forEach { t -> tf[t] = (tf[t] ?: 0) + 1 }
            var bm25 = 0.0
            for (t in qTokens) {
                val f = tf[t] ?: 0
                if (f == 0) continue
                val dfT = df[t] ?: 0
                val idf = ln(1.0 + (n - dfT + 0.5) / (dfT + 0.5))
                val norm = f + K1 * (1 - B + B * toks.size / avgLen)
                bm25 += idf * (f * (K1 + 1)) / norm
            }
            val vector = cosine(qVec, vectorOf(docs[i]))
            val ageDays = ((now - note.updatedAt).coerceAtLeast(0L) / 86_400_000.0)
            val recency = RECENCY_WEIGHT * exp(-ageDays / 30.0)
            val score = bm25 * BM25_WEIGHT + vector * VECTOR_WEIGHT + recency
            Scored(note, score, bm25, vector)
        }
        val pinned = scored.filter { it.note.pinned }.sortedWith(
            compareByDescending<Scored> { it.score }.thenByDescending { it.note.updatedAt },
        )
        val normal = scored.filter { !it.note.pinned }.sortedWith(
            compareByDescending<Scored> { it.score }.thenByDescending { it.note.updatedAt },
        )
        return pinned + normal
    }

    private fun docText(note: Note): String = buildString {
        append(note.title).append('\n')
        if (note.tag.isNotBlank()) append(note.tag).append('\n')
        append(note.body)
    }

    /** 英文/数字词 + 中文单字/二元组；小写归一，保留词频供 BM25 使用。 */
    internal fun tokenize(text: String): List<String> {
        val lower = text.lowercase()
        val out = ArrayList<String>()
        Regex("[a-z0-9_]{2,}").findAll(lower).forEach { m -> out += m.value }
        Regex("[\\u4e00-\\u9fff]+").findAll(lower).forEach { m ->
            val s = m.value
            if (s.length == 1) {
                out += s
            } else {
                for (i in 0 until s.length - 1) {
                    out += s.substring(i, i + 2)
                    if (s.length <= 8) out += s.substring(i, i + 1)
                }
            }
        }
        return out
    }

    /** 字符 2-gram + 英文词袋的 256 维哈希向量（L2 归一化），用于模糊相关度兜底。 */
    internal fun vectorOf(text: String): DoubleArray {
        val v = DoubleArray(DIM)
        val lower = text.lowercase()
        val compact = buildString {
            lower.forEach { c ->
                if (!c.isWhitespace() && c !in "，。,.!?！？；;：:、/\\()（）[]【】\"'`~@#$%^&*+=|<>{}") append(c)
            }
        }
        fun addFeature(feature: String, weight: Double = 1.0) {
            if (feature.isBlank()) return
            val h = feature.hashCode()
            val idx = (h and 0x7fffffff) % DIM
            val sign = if ((h ushr 16) and 1 == 0) 1.0 else -1.0
            v[idx] += sign * weight
        }
        if (compact.length >= 2) {
            for (i in 0 until compact.length - 1) addFeature(compact.substring(i, i + 2))
        } else if (compact.isNotEmpty()) {
            addFeature(compact)
        }
        Regex("[a-z0-9_]{2,}").findAll(lower).forEach { addFeature(it.value, 1.5) }
        var sum = 0.0
        for (x in v) sum += x * x
        val norm = kotlin.math.sqrt(sum)
        if (norm > 0.0) for (i in v.indices) v[i] /= norm
        return v
    }

    private fun cosine(a: DoubleArray, b: DoubleArray): Double {
        if (a.size != b.size) return 0.0
        var dot = 0.0
        for (i in a.indices) dot += a[i] * b[i]
        return dot
    }
}

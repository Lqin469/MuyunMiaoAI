package com.muyun.miao.core.ai

import com.muyun.miao.core.model.AiConfig
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 协议解码单元测试（v0.1.60，审计问题 5 / 7 / 13）。 */
class CloudProtocolsTest {

    private fun completedEvent(fullText: String): String = JSONObject().apply {
        put("type", "response.completed")
        put("response", JSONObject().apply {
            put("usage", JSONObject().put("input_tokens", 10).put("output_tokens", 5))
            put("output", org.json.JSONArray().put(JSONObject().apply {
                put("content", org.json.JSONArray().put(JSONObject().apply {
                    put("type", "output_text")
                    put("text", fullText)
                }))
            }))
        })
    }.toString()

    @Test
    fun responsesCompleted_doesNotDuplicateAfterDelta() {
        val codec = Codecs.forProvider(CloudProvider.OPENAI)
        val state = StreamState()
        val delta = JSONObject().put("type", "response.output_text.delta").put("delta", "你好").toString()
        val first = codec.decodeFrame(delta, state)
        assertTrue(first.any { it is ChatChunk.Delta && it.text == "你好" })
        assertTrue(state.sawTextDelta)

        val second = codec.decodeFrame(completedEvent("你好，完整正文"), state)
        assertTrue("已收到增量后不应再发完整正文", second.none { it is ChatChunk.Delta })
        assertTrue(second.any { it is ChatChunk.Done })
    }

    @Test
    fun responsesCompleted_fallsBackToFullTextWithoutDelta() {
        val codec = Codecs.forProvider(CloudProvider.OPENAI)
        val state = StreamState()
        val chunks = codec.decodeFrame(completedEvent("只回整包的中转正文"), state)
        assertTrue(chunks.any { it is ChatChunk.Delta && it.text == "只回整包的中转正文" })
    }

    @Test
    fun anthropicRequest_dropsLeadingAssistantAfterTrim() {
        val codec = Codecs.forProvider(CloudProvider.ANTHROPIC)
        val turns = listOf(
            ChatTurn("user", "x".repeat(1500)),
            ChatTurn("assistant", "y".repeat(1400)),
            ChatTurn("user", "继续"),
        )
        val config = AiConfig(provider = CloudProvider.ANTHROPIC, baseUrl = "https://api.anthropic.com", apiKey = "test", model = "claude-test", maxTokens = 1024)
        val req = codec.chatRequest(config, "system", turns)
        val body = req.body?.let { okio.Buffer().also { buf -> it.writeTo(buf) }.readUtf8() }.orEmpty()
        val messages = JSONObject(body).getJSONArray("messages")
        assertNotNull(messages)
        assertTrue(messages.length() > 0)
        assertEquals("user", messages.getJSONObject(0).getString("role"))
    }

    @Test
    fun openAiUsage_parsesCacheHitTokens() {
        val codec = Codecs.forProvider(CloudProvider.OPENAI)
        val payload = JSONObject().apply {
            put("choices", org.json.JSONArray())
            put("usage", JSONObject().apply {
                put("prompt_tokens", 200)
                put("completion_tokens", 20)
                put("prompt_cache_hit_tokens", 128)
            })
        }.toString()
        val chunks = codec.decodeFrame(payload, StreamState())
        val usage = chunks.filterIsInstance<ChatChunk.Usage>().firstOrNull()
        assertNotNull(usage)
        assertEquals(200, usage!!.inputTokens)
        assertEquals(20, usage.outputTokens)
        assertEquals(128, usage.cachedTokens)
    }

    @Test
    fun openAiReasoningDedupesReasoningAndReasoningContentInSameFrame() {
        val codec = Codecs.forProvider(CloudProvider.OPENAI)
        val state = StreamState()
        val frame = JSONObject().apply {
            put("choices", org.json.JSONArray().put(JSONObject().apply {
                put("delta", JSONObject().apply {
                    put("reasoning_content", "先想一步")
                    put("reasoning", "先想一步")
                    put("content", "答案")
                })
            }))
        }.toString()
        val chunks = codec.decodeFrame(frame, state)
        val reasoning = chunks.filterIsInstance<ChatChunk.Reasoning>()
        assertEquals(1, reasoning.size)
        assertEquals("先想一步", reasoning[0].text)
        assertTrue(chunks.any { it is ChatChunk.Delta && it.text == "答案" })
        // 同一响应后续帧只采纳已锁定字段，另一字段重复内容不再写入
        val frame2 = JSONObject().apply {
            put("choices", org.json.JSONArray().put(JSONObject().apply {
                put("delta", JSONObject().apply {
                    put("reasoning", "先想一步")
                    put("reasoning_content", "第二步")
                })
            }))
        }.toString()
        val chunks2 = codec.decodeFrame(frame2, state)
        assertEquals(listOf("第二步"), chunks2.filterIsInstance<ChatChunk.Reasoning>().map { it.text })
        // 整包重发已累计的推理文本不重复写入
        assertEquals("", state.acceptReasoning("先想一步第二步"))
    }

    @Test
    fun openAiContentThinkBlockIsStrippedFromAssistantContent() {
        val codec = Codecs.forProvider(CloudProvider.OPENAI)
        val openTag = "<" + "think" + ">"
        val closeTag = "<" + "/think" + ">"
        val frame = JSONObject().apply {
            put("choices", org.json.JSONArray().put(JSONObject().apply {
                put("delta", JSONObject().apply {
                    put("content", openTag + "思考过程" + closeTag + "最终回答")
                })
            }))
        }.toString()
        val state = StreamState()
        val chunks = codec.decodeFrame(frame, state)
        assertTrue(chunks.none { it is ChatChunk.Delta && it.text.contains("思考过程") })
        assertTrue(chunks.any { it is ChatChunk.Delta && it.text.contains("最终回答") })
        assertTrue(chunks.any { it is ChatChunk.Reasoning && it.text.contains("思考过程") })
    }

    @Test
    fun sanitizeTurnsStripsThinkingBlocksAndDropsEmptyAssistant() {
        val openTag = "<" + "think" + ">"
        val closeTag = "<" + "/think" + ">"
        val turns = listOf(
            ChatTurn("user", "问题"),
            ChatTurn("assistant", openTag + "旧思考链" + closeTag + "旧回答"),
            ChatTurn("assistant", openTag + "只有思考" + closeTag),
            ChatTurn("user", "继续"),
        )
        val cleaned = sanitizeTurnsForRequest(turns)
        assertEquals(3, cleaned.size)
        assertEquals("旧回答", cleaned[1].content)
        assertTrue(cleaned.none { it.content.contains("旧思考链") || it.content.contains("只有思考") })
    }

    @Test
    fun usageParsesOutputTokensDetailsThinkingTokens() {
        val codec = Codecs.forProvider(CloudProvider.OPENAI)
        val payload = JSONObject().apply {
            put("choices", org.json.JSONArray())
            put("usage", JSONObject().apply {
                put("prompt_tokens", 100)
                put("completion_tokens", 50)
                put("output_tokens_details", JSONObject().put("thinking_tokens", 42))
            })
        }.toString()
        val usage = codec.decodeFrame(payload, StreamState()).filterIsInstance<ChatChunk.Usage>().firstOrNull()
        assertNotNull(usage)
        assertEquals(42, usage!!.thinkingTokens)
    }

    @Test
    fun anthropicBudgetTokensCappedByMaxTokens() {
        val codec = Codecs.forProvider(CloudProvider.ANTHROPIC)
        val config = AiConfig(
            provider = CloudProvider.ANTHROPIC,
            baseUrl = "https://api.anthropic.com",
            apiKey = "test",
            model = "claude-test",
            maxTokens = 2048,
            reasoningEffort = "high",
        )
        val req = codec.chatRequest(config, "system", listOf(ChatTurn("user", "你好")))
        val body = req.body?.let { okio.Buffer().also { buf -> it.writeTo(buf) }.readUtf8() }.orEmpty()
        val obj = JSONObject(body)
        val budget = obj.getJSONObject("thinking").getInt("budget_tokens")
        assertTrue("budget 不应超过 maxTokens 的一半", budget <= 1024)
        assertTrue("max_tokens 必须大于 budget", obj.getInt("max_tokens") > budget)
    }

    @Test
    fun openAiRequestSendsReasoningEffort() {
        val codec = Codecs.forProvider(CloudProvider.OPENAI)
        val config = AiConfig(
            provider = CloudProvider.OPENAI,
            baseUrl = "https://api.deepseek.com/v1",
            apiKey = "test",
            model = "deepseek-reasoner",
            reasoningEffort = "low",
        )
        val req = codec.chatRequest(config, "system", listOf(ChatTurn("user", "你好")))
        val body = req.body?.let { okio.Buffer().also { buf -> it.writeTo(buf) }.readUtf8() }.orEmpty()
        assertEquals("low", JSONObject(body).getString("reasoning_effort"))
    }

    @Test
    fun anthropicRequestMarksSystemForPromptCache() {
        val codec = Codecs.forProvider(CloudProvider.ANTHROPIC)
        val config = AiConfig(provider = CloudProvider.ANTHROPIC, baseUrl = "https://api.anthropic.com", apiKey = "test", model = "claude-test", maxTokens = 1024)
        val req = codec.chatRequest(config, "stable system prompt", listOf(ChatTurn("user", "你好")))
        val body = req.body?.let { okio.Buffer().also { buf -> it.writeTo(buf) }.readUtf8() }.orEmpty()
        val system = JSONObject(body).getJSONArray("system")
        assertEquals(1, system.length())
        assertEquals("ephemeral", system.getJSONObject(0).getJSONObject("cache_control").getString("type"))
    }
}

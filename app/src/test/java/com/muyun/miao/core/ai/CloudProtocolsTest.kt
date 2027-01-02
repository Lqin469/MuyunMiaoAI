package com.muyun.miao.core.ai

import com.muyun.miao.core.model.CloudProvider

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

    // ---------------- v0.2.03 原生 function calling ----------------

    private fun bodyOf(req: okhttp3.Request): JSONObject {
        val body = req.body?.let { okio.Buffer().also { buf -> it.writeTo(buf) }.readUtf8() }.orEmpty()
        return JSONObject(body)
    }

    private val sampleTools = listOf(
        ToolDefinition(
            name = "env_call",
            description = "在真实 Linux 容器内调用环境/工具",
            parameters = JSONObject()
                .put("type", "object")
                .put("properties", JSONObject().put("name", JSONObject().put("type", "string")).put("command", JSONObject().put("type", "string")))
                .put("required", org.json.JSONArray().put("name")),
        ),
    )

    @Test
    fun openAiRequest_includesNativeToolsAndToolTurns() {
        val codec = Codecs.forProvider(CloudProvider.OPENAI)
        val config = AiConfig(provider = CloudProvider.OPENAI, baseUrl = "https://api.deepseek.com/v1", apiKey = "k", model = "mock-model", maxTokens = 2048)
        val turns = listOf(
            ChatTurn("user", "检查环境"),
            ChatTurn(
                "assistant",
                "",
                toolCalls = listOf(com.muyun.miao.core.model.ToolCallRecord("call_1", "env_call", "{\"name\":\"lite\",\"command\":\"pwd\"}")),
            ),
            ChatTurn("tool", "{\"status\":\"success\",\"data\":{\"output\":\"/root/workspace\"}}", toolCallId = "call_1", toolName = "env_call"),
        )
        val body = bodyOf(codec.chatRequest(config, "system", turns, sampleTools))
        assertEquals("auto", body.getString("tool_choice"))
        val tool = body.getJSONArray("tools").getJSONObject(0)
        assertEquals("function", tool.getString("type"))
        assertEquals("env_call", tool.getJSONObject("function").getString("name"))
        assertNotNull(tool.getJSONObject("function").getJSONObject("parameters"))
        val msgs = body.getJSONArray("messages")
        var assistant: JSONObject? = null
        var toolMsg: JSONObject? = null
        for (i in 0 until msgs.length()) {
            val m = msgs.getJSONObject(i)
            if (m.optString("role") == "assistant") assistant = m
            if (m.optString("role") == "tool") toolMsg = m
        }
        assertNotNull(assistant)
        val tc = assistant!!.getJSONArray("tool_calls").getJSONObject(0)
        assertEquals("call_1", tc.getString("id"))
        assertEquals("env_call", tc.getJSONObject("function").getString("name"))
        assertTrue(tc.getJSONObject("function").getString("arguments").contains("\"command\":\"pwd\""))
        assertNotNull(toolMsg)
        assertEquals("call_1", toolMsg!!.getString("tool_call_id"))
    }

    @Test
    fun openAiStreamingToolCalls_aggregateAcrossFramesAndIgnoreEmptyFields() {
        val codec = Codecs.forProvider(CloudProvider.OPENAI)
        val state = StreamState()
        val f1 = JSONObject().apply {
            put("choices", org.json.JSONArray().put(JSONObject().apply {
                put("delta", JSONObject().apply {
                    put("tool_calls", org.json.JSONArray().put(JSONObject().apply {
                        put("index", 0)
                        put("id", "call_a")
                        put("function", JSONObject().apply { put("name", "env_call"); put("arguments", "{\"name\":") })
                    }))
                })
            }))
        }.toString()
        val f2 = JSONObject().apply {
            put("choices", org.json.JSONArray().put(JSONObject().apply {
                put("delta", JSONObject().apply {
                    put("tool_calls", org.json.JSONArray().put(JSONObject().apply {
                        put("index", 0)
                        put("id", "")
                        put("function", JSONObject().apply { put("name", ""); put("arguments", "\"lite\",\"command\":\"pwd\"}") })
                    }))
                })
            }))
        }.toString()
        val f3 = JSONObject().apply {
            put("choices", org.json.JSONArray().put(JSONObject().apply {
                put("delta", JSONObject())
                put("finish_reason", "tool_calls")
            }))
        }.toString()
        val chunks = codec.decodeFrame(f1, state) + codec.decodeFrame(f2, state) + codec.decodeFrame(f3, state)
        val call = chunks.filterIsInstance<ChatChunk.ToolCall>().single()
        assertEquals("call_a", call.id)
        assertEquals("env_call", call.name)
        val args = JSONObject(call.arguments)
        assertEquals("lite", args.getString("name"))
        assertEquals("pwd", args.getString("command"))
        assertTrue(chunks.any { it is ChatChunk.Done && it.reason == "tool_calls" })
    }

    @Test
    fun sanitizeTurns_dropsOrphanToolAndUnansweredToolCall() {
        val turns = listOf(
            ChatTurn("tool", "orphan", toolCallId = "gone", toolName = "env_call"),
            ChatTurn("user", "hi"),
            ChatTurn(
                "assistant",
                "",
                toolCalls = listOf(
                    com.muyun.miao.core.model.ToolCallRecord("call_1", "env_call", "{\"name\":\"lite\"}"),
                    com.muyun.miao.core.model.ToolCallRecord("call_2", "read_file", "{\"path\":\"a\"}"),
                ),
            ),
            ChatTurn("tool", "ok", toolCallId = "call_1", toolName = "env_call"),
            ChatTurn("tool", "extra", toolCallId = "unknown", toolName = "env_call"),
        )
        val cleaned = sanitizeTurnsForRequest(turns)
        assertEquals(listOf("user", "assistant", "tool"), cleaned.map { it.role })
        assertEquals(listOf("call_1"), cleaned[1].toolCalls.map { it.id })
        assertEquals("call_1", cleaned[2].toolCallId)
    }

    @Test
    fun anthropicRequest_nativeToolsAndToolBlocks() {
        val codec = Codecs.forProvider(CloudProvider.ANTHROPIC)
        val config = AiConfig(
            provider = CloudProvider.ANTHROPIC,
            baseUrl = "https://api.anthropic.com",
            apiKey = "k",
            model = "claude-test",
            maxTokens = 2048,
        )
        val turns = listOf(
            ChatTurn("user", "检查环境"),
            ChatTurn(
                "assistant",
                "",
                toolCalls = listOf(
                    com.muyun.miao.core.model.ToolCallRecord("toolu_1", "env_call", "{\"name\":\"lite\",\"command\":\"pwd\"}"),
                    com.muyun.miao.core.model.ToolCallRecord("toolu_2", "read_file", "{\"path\":\"a.txt\"}"),
                ),
            ),
            ChatTurn("tool", "{\"status\":\"success\"}", toolCallId = "toolu_1", toolName = "env_call"),
            ChatTurn("tool", "{\"status\":\"success\"}", toolCallId = "toolu_2", toolName = "read_file"),
        )
        val body = bodyOf(codec.chatRequest(config, "system", turns, sampleTools))
        val tools = body.getJSONArray("tools")
        assertEquals("env_call", tools.getJSONObject(0).getString("name"))
        assertEquals("object", tools.getJSONObject(0).getJSONObject("input_schema").getString("type"))
        assertEquals("ephemeral", tools.getJSONObject(0).getJSONObject("cache_control").getString("type"))
        val msgs = body.getJSONArray("messages")
        assertEquals(3, msgs.length())
        val assistant = msgs.getJSONObject(1)
        assertEquals("assistant", assistant.getString("role"))
        val blocks = assistant.getJSONArray("content")
        assertEquals("tool_use", blocks.getJSONObject(0).getString("type"))
        assertEquals("toolu_1", blocks.getJSONObject(0).getString("id"))
        assertEquals("lite", blocks.getJSONObject(0).getJSONObject("input").getString("name"))
        val userTools = msgs.getJSONObject(2)
        assertEquals("user", userTools.getString("role"))
        val resultBlocks = userTools.getJSONArray("content")
        assertEquals(2, resultBlocks.length())
        assertEquals("tool_result", resultBlocks.getJSONObject(0).getString("type"))
        assertEquals("toolu_2", resultBlocks.getJSONObject(1).getString("tool_use_id"))
    }

    @Test
    fun anthropicStreamingToolUse_emitsToolCallAndSingleDone() {
        val codec = Codecs.forProvider(CloudProvider.ANTHROPIC)
        val state = StreamState()
        val start = JSONObject().apply {
            put("type", "content_block_start")
            put("index", 0)
            put("content_block", JSONObject().apply {
                put("type", "tool_use"); put("id", "toolu_1"); put("name", "env_call")
            })
        }.toString()
        val delta1 = JSONObject().apply {
            put("type", "content_block_delta"); put("index", 0)
            put("delta", JSONObject().apply { put("type", "input_json_delta"); put("partial_json", "{\"name\":\"lite\",") })
        }.toString()
        val delta2 = JSONObject().apply {
            put("type", "content_block_delta"); put("index", 0)
            put("delta", JSONObject().apply { put("type", "input_json_delta"); put("partial_json", "\"command\":\"pwd\"}") })
        }.toString()
        val msgDelta = JSONObject().apply {
            put("type", "message_delta")
            put("delta", JSONObject().put("stop_reason", "tool_use"))
            put("usage", JSONObject().put("output_tokens", 12))
        }.toString()
        val stop = JSONObject().put("type", "message_stop").toString()
        val chunks = codec.decodeFrame(start, state) + codec.decodeFrame(delta1, state) +
            codec.decodeFrame(delta2, state) + codec.decodeFrame(msgDelta, state) + codec.decodeFrame(stop, state)
        val call = chunks.filterIsInstance<ChatChunk.ToolCall>().single()
        assertEquals("toolu_1", call.id)
        assertEquals("env_call", call.name)
        assertEquals("lite", JSONObject(call.arguments).getString("name"))
        assertEquals(1, chunks.count { it is ChatChunk.Done })
        assertTrue(chunks.any { it is ChatChunk.Done && it.reason == "tool_use" })
    }

    @Test
    fun geminiRequest_nativeToolsAndFunctionResponseContents() {
        val codec = Codecs.forProvider(CloudProvider.GEMINI)
        val config = AiConfig(provider = CloudProvider.GEMINI, baseUrl = "https://generativelanguage.googleapis.com/v1beta", apiKey = "k", model = "gemini-2.5-pro", maxTokens = 2048)
        val turns = listOf(
            ChatTurn("user", "检查环境"),
            ChatTurn(
                "assistant",
                "",
                toolCalls = listOf(com.muyun.miao.core.model.ToolCallRecord("call_1", "env_call", "{\"name\":\"lite\",\"command\":\"pwd\"}")),
            ),
            ChatTurn("tool", "{\"status\":\"success\"}", toolCallId = "call_1", toolName = "env_call"),
        )
        val body = bodyOf(codec.chatRequest(config, "system", turns, sampleTools))
        val decl = body.getJSONArray("tools").getJSONObject(0).getJSONArray("functionDeclarations").getJSONObject(0)
        assertEquals("env_call", decl.getString("name"))
        val contents = body.getJSONArray("contents")
        assertEquals(3, contents.length())
        val modelParts = contents.getJSONObject(1).getJSONArray("parts")
        assertEquals("env_call", modelParts.getJSONObject(0).getJSONObject("functionCall").getString("name"))
        val userParts = contents.getJSONObject(2).getJSONArray("parts")
        val fr = userParts.getJSONObject(0).getJSONObject("functionResponse")
        assertEquals("env_call", fr.getString("name"))
        assertEquals("call_1", fr.getString("id"))
    }

    @Test
    fun geminiStreamingFunctionCall_emitsToolCallAtFinish() {
        val codec = Codecs.forProvider(CloudProvider.GEMINI)
        val state = StreamState()
        val callFrame = JSONObject().apply {
            put("candidates", org.json.JSONArray().put(JSONObject().apply {
                put("content", JSONObject().put("parts", org.json.JSONArray().put(JSONObject().apply {
                    put("functionCall", JSONObject().apply {
                        put("name", "env_call")
                        put("args", JSONObject().put("name", "lite").put("command", "pwd"))
                    })
                })))
                put("finishReason", "STOP")
            }))
        }.toString()
        val chunks = codec.decodeFrame(callFrame, state)
        val call = chunks.filterIsInstance<ChatChunk.ToolCall>().single()
        assertEquals("env_call", call.name)
        assertEquals("lite", JSONObject(call.arguments).getString("name"))
        assertTrue(chunks.any { it is ChatChunk.Done && it.reason == "stop" })
    }


    @Test
    fun deepseekThinkingMode_passesReasoningContentOnAllAssistantTurnsWhenToolsPresent() {
        // v0.5.3：DeepSeek 思考模式 + tools 要求所有 assistant 历史消息都回传 reasoning_content（空串也要带），
        // 否则 400「The reasoning_content in the thinking mode must be passed back to the API」（见运行日志）。
        val codec = Codecs.forProvider(CloudProvider.OPENAI)
        val cfg = AiConfig(provider = CloudProvider.OPENAI, baseUrl = "https://api.deepseek.com/v1", apiKey = "k", model = "deepseek-flash", maxTokens = 2048)
        val turns = listOf(
            ChatTurn("user", "继续开发"),
            ChatTurn("assistant", "先看代码结构", reasoning = "第一轮思考"),
            ChatTurn("user", "继续"),
            ChatTurn("assistant", "", toolCalls = listOf(com.muyun.miao.core.model.ToolCallRecord("call_1", "env_call", "{}")), reasoning = ""),
            ChatTurn("tool", "ok", toolCallId = "call_1", toolName = "env_call"),
        )
        val body = bodyOf(codec.chatRequest(cfg, "sys", turns, sampleTools))
        val msgs = body.getJSONArray("messages")
        val assistants = (0 until msgs.length()).map { msgs.getJSONObject(it) }.filter { it.getString("role") == "assistant" }
        assertEquals(2, assistants.size)
        assertTrue("无工具调用的 assistant 也必须带 reasoning_content", assistants[0].has("reasoning_content"))
        assertEquals("第一轮思考", assistants[0].getString("reasoning_content"))
        assertTrue("带 tool_calls 但思考为空也必须是空串字段", assistants[1].has("reasoning_content"))
        assertEquals("", assistants[1].getString("reasoning_content"))

        // 非 DeepSeek 模型不额外塞 reasoning_content（避免污染其他服务商请求）
        val other = AiConfig(provider = CloudProvider.OPENAI, baseUrl = "https://api.openai.com/v1", apiKey = "k", model = "gpt-4o", maxTokens = 2048)
        val body2 = bodyOf(codec.chatRequest(other, "sys", turns, sampleTools))
        val msgs2 = body2.getJSONArray("messages")
        val firstAssistant = (0 until msgs2.length()).map { msgs2.getJSONObject(it) }.first { it.getString("role") == "assistant" }
        assertTrue(!firstAssistant.has("reasoning_content"))
    }
}

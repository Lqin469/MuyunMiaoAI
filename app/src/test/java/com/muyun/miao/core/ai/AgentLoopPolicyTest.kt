package com.muyun.miao.core.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentLoopPolicyTest {

    @Test
    fun toolCalls_areNotCappedAtTwelve() {
        assertTrue(AgentLoopPolicy.canExecuteToolCall(0))
        assertTrue(AgentLoopPolicy.canExecuteToolCall(12))
        assertTrue(AgentLoopPolicy.canExecuteToolCall(13))
        assertTrue(AgentLoopPolicy.canExecuteToolCall(120))
    }

    @Test
    fun autoContinue_keepsDrivingBeyondTwelveRounds() {
        assertTrue(AgentLoopPolicy.shouldAutoContinue(12, pendingStop = true, deliveryBlocked = false, repeatBlocked = false))
        assertTrue(AgentLoopPolicy.shouldAutoContinue(99, pendingStop = false, deliveryBlocked = true, repeatBlocked = false))
    }

    @Test
    fun autoContinue_stopsWhenModelRepeatsSameText() {
        assertFalse(AgentLoopPolicy.shouldAutoContinue(3, pendingStop = true, deliveryBlocked = false, repeatBlocked = true))
    }

    @Test
    fun autoContinue_falseWhenTaskComplete() {
        assertFalse(AgentLoopPolicy.shouldAutoContinue(0, pendingStop = false, deliveryBlocked = false, repeatBlocked = false))
    }

    @Test
    fun truncationContinue_hasIndependentBound() {
        assertTrue(AgentLoopPolicy.canContinueTruncated(0))
        assertTrue(AgentLoopPolicy.canContinueTruncated(AgentLoopPolicy.MAX_TRUNCATION_CONTINUES - 1))
        assertFalse(AgentLoopPolicy.canContinueTruncated(AgentLoopPolicy.MAX_TRUNCATION_CONTINUES))
    }

    @Test
    fun protocolRounds_haveHighSafetyCeiling() {
        assertTrue(AgentLoopPolicy.canRunProtocolRound(0))
        assertTrue(AgentLoopPolicy.canRunProtocolRound(12))
        assertTrue(AgentLoopPolicy.canRunProtocolRound(AgentLoopPolicy.MAX_PROTOCOL_ROUNDS - 1))
        assertFalse(AgentLoopPolicy.canRunProtocolRound(AgentLoopPolicy.MAX_PROTOCOL_ROUNDS))
    }
}

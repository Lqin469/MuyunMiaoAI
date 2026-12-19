package com.muyun.miao.ui

import com.muyun.miao.R

/**
 * 桌宠动作库（v0.1.48）：
 * 由用户提供的 3 张角色图重新抠图生成 30 个透明底精灵（pet_action_01..30），
 * 覆盖日常动作 10 / 交互动作 10 / 状态动作 10；点击桌宠按顺序切换并显示动作名气泡，
 * 空闲时自动随机播放日常动作。
 */
data class PetAction(
    val key: String,
    val label: String,
    val category: String,
    val iconRes: Int,
    /** 循环动作（待机呼吸）或播放时长（毫秒）。 */
    val loop: Boolean = false,
    val durationMs: Long = 2200L,
    val bubble: String = "",
)

object PetActions {
    const val CAT_DAILY = "日常动作"
    const val CAT_INTERACT = "交互动作"
    const val CAT_STATUS = "状态动作"

    val daily: List<PetAction> = listOf(
        PetAction("idle", "待机呼吸", CAT_DAILY, R.drawable.pet_action_11, loop = true, bubble = "噗噜～待机中"),
        PetAction("blink", "眨眼", CAT_DAILY, R.drawable.pet_action_12, durationMs = 1600L, bubble = "眨眨眼～"),
        PetAction("look", "左右张望", CAT_DAILY, R.drawable.pet_action_13, durationMs = 2600L, bubble = "东张西望～"),
        PetAction("sit", "坐下", CAT_DAILY, R.drawable.pet_action_15, durationMs = 3000L, bubble = "坐下歇一会儿"),
        PetAction("daydream", "趴下发呆", CAT_DAILY, R.drawable.pet_action_20, durationMs = 3200L, bubble = "发呆中…"),
        PetAction("walk", "小步走动", CAT_DAILY, R.drawable.pet_action_16, durationMs = 3600L, bubble = "小步走走～"),
        PetAction("run", "奔跑", CAT_DAILY, R.drawable.pet_action_17, durationMs = 2400L, bubble = "哒哒哒奔跑！"),
        PetAction("jump", "跳跃", CAT_DAILY, R.drawable.pet_action_19, durationMs = 1800L, bubble = "跳一下！"),
        PetAction("climb", "攀爬", CAT_DAILY, R.drawable.pet_action_18, durationMs = 2400L, bubble = "努力爬呀爬"),
        PetAction("think", "思考", CAT_DAILY, R.drawable.pet_action_14, durationMs = 2800L, bubble = "让我想想…"),
    )

    val interaction: List<PetAction> = listOf(
        PetAction("wave", "挥手", CAT_INTERACT, R.drawable.pet_action_01, durationMs = 2000L, bubble = "哈喽～挥挥手！"),
        PetAction("welcome", "开心迎接", CAT_INTERACT, R.drawable.pet_action_02, durationMs = 2200L, bubble = "开心迎接你～"),
        PetAction("pat", "被摸头", CAT_INTERACT, R.drawable.pet_action_03, durationMs = 2200L, bubble = "蹭蹭～被摸头啦"),
        PetAction("hold", "抱住物品", CAT_INTERACT, R.drawable.pet_action_04, durationMs = 2400L, bubble = "抱住不撒手～"),
        PetAction("clap", "拍掌", CAT_INTERACT, R.drawable.pet_action_05, durationMs = 2000L, bubble = "拍拍手～"),
        PetAction("spin", "转圈", CAT_INTERACT, R.drawable.pet_action_06, durationMs = 1800L, bubble = "转个圈圈～"),
        PetAction("drop", "掉落回弹", CAT_INTERACT, R.drawable.pet_action_07, durationMs = 1800L, bubble = "掉下来又弹起来啦"),
        PetAction("grab", "抓边缘", CAT_INTERACT, R.drawable.pet_action_08, durationMs = 2200L, bubble = "抓住边缘啦！"),
        PetAction("gift", "递礼物", CAT_INTERACT, R.drawable.pet_action_10, durationMs = 2400L, bubble = "送你一份小礼物～"),
        PetAction("cuddle", "撒娇贴近", CAT_INTERACT, R.drawable.pet_action_09, durationMs = 2400L, bubble = "贴贴～最喜欢你了"),
    )

    val status: List<PetAction> = listOf(
        PetAction("angry", "生气", CAT_STATUS, R.drawable.pet_action_21, durationMs = 2200L, bubble = "哼！生气啦"),
        PetAction("wronged", "委屈", CAT_STATUS, R.drawable.pet_action_22, durationMs = 2400L, bubble = "有点委屈…"),
        PetAction("shy", "害羞", CAT_STATUS, R.drawable.pet_action_23, durationMs = 2400L, bubble = "害羞捂脸～"),
        PetAction("drowsy", "困倦", CAT_STATUS, R.drawable.pet_action_24, durationMs = 2600L, bubble = "好困呀…"),
        PetAction("sleep", "睡觉", CAT_STATUS, R.drawable.pet_action_25, durationMs = 3600L, bubble = "呼呼大睡 Zzz"),
        PetAction("surprised", "惊讶", CAT_STATUS, R.drawable.pet_action_26, durationMs = 1800L, bubble = "哇！吓了一跳"),
        PetAction("confused", "疑惑", CAT_STATUS, R.drawable.pet_action_27, durationMs = 2200L, bubble = "咦？怎么回事"),
        PetAction("laugh", "开心大笑", CAT_STATUS, R.drawable.pet_action_28, durationMs = 2200L, bubble = "哈哈哈笑出声～"),
        PetAction("sad", "难过", CAT_STATUS, R.drawable.pet_action_29, durationMs = 2600L, bubble = "呜呜好难过…"),
        PetAction("celebrate", "庆祝欢呼", CAT_STATUS, R.drawable.pet_action_30, durationMs = 2600L, bubble = "好耶！庆祝一下！"),
    )

    val all: List<PetAction> = daily + interaction + status

    private val byKey: Map<String, PetAction> = all.associateBy { it.key }

    fun byKey(key: String): PetAction = byKey[key] ?: daily.first()

    val idleAction: PetAction get() = daily.first()
}

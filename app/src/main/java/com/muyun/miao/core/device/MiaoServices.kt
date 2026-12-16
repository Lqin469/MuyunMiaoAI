package com.muyun.miao.core.device

import android.app.Application
import com.muyun.miao.core.device.antburnin.AntiBurnInBlackState
import com.muyun.miao.core.device.antburnin.AntiBurnInSettingsRepository
import com.muyun.miao.core.device.antburnin.TaskRuntimeState
import com.muyun.miao.core.device.overlay.AgentOverlayService
import com.muyun.miao.core.device.overlay.AskUserQuestionManager
import com.muyun.miao.core.device.overlay.OverlayController
import com.muyun.miao.core.device.overlay.OverlayFeed
import com.muyun.miao.core.device.overlay.OverlaySettingsRepository
import com.muyun.miao.core.device.overlay.ToolPermissionManager

/**
 * 手动单例容器：承接 Aiqyll 中由 Hilt @Singleton 提供的防烧屏 / 悬浮窗依赖。
 *
 * Aiqyll 用 Hilt 注入（@AndroidEntryPoint / @HiltViewModel / @Inject constructor）；
 * 沐云杪AI 故意不引入 DI 框架（见 CONVENTIONS），因此把原来的注入点改为本对象持有，
 * 各 Service / ViewModel 通过 MiaoServices 取同一份实例，语义与原 @Singleton 一致。
 */
object MiaoServices {

    private lateinit var app: Application

    /** 由 MiaoApp.onCreate 最先调用一次。 */
    fun init(application: Application) {
        app = application
    }

    // ── 防烧屏（Aiqyll feature/settings 移植） ──
    val taskRuntimeState: TaskRuntimeState by lazy { TaskRuntimeState() }
    val antiBurnInSettings: AntiBurnInSettingsRepository by lazy { AntiBurnInSettingsRepository(app) }
    val antiBurnInBlackState: AntiBurnInBlackState by lazy { AntiBurnInBlackState() }

    // ── 悬浮窗 / 悬浮球（Aiqyll feature/overlay 移植） ──
    val overlayFeed: OverlayFeed by lazy { OverlayFeed() }
    val overlaySettings: OverlaySettingsRepository by lazy { OverlaySettingsRepository(app) }
    val overlayController: OverlayController by lazy {
        OverlayController(app, overlaySettings, overlayFeed)
    }
    val askUserQuestions: AskUserQuestionManager by lazy { AskUserQuestionManager() }
    val toolPermissions: ToolPermissionManager by lazy { ToolPermissionManager() }

    /** 服务是否在运行（供诊断/测试使用）。 */
    val overlayRunning: Boolean get() = AgentOverlayService.isRunning
}

# 技术栈与运行方式

## 技术栈

| 项 | 值 | 证据 |
|---|---|---|
| 语言 | Kotlin 2.1.20（38 个 `.kt` 文件；桌宠为 Canvas 矢量绘制无位图资源） | `gradle/libs.versions.toml`、`app/src/main/java` ✅ |
| 框架 | Jetpack Compose（BOM 2026.05.00）+ Material3 + Activity Compose 1.10.1 | `app/build.gradle.kts` ✅ |
| 构建 | AGP 8.9.2 / Gradle 8.14（本机分发） / JDK 17 | 实际构建通过 ✅ |
| 网络 | OkHttp 5.1.0 | `libs.versions.toml` ✅ |
| 持久化 | DataStore Preferences 1.1.7（JSON 字符串） | `core/data/MiaoStore.kt` ✅ |
| 测试框架 | 无（用户未授权功能测试） | — |
| 基线提交 | 见 `STATE.json.git.commit` | git ✅ |

## 运行

| 动作 | 命令 | 验证结果 |
|---|---|---|
| 构建（编译） | `JAVA_HOME=C:/Users/admin/.jdks/jbr-17.0.14 <gradle-8.14> :app:compileDebugKotlin --offline -Pandroid.overridePathCheck=true` | ✅ v0.1.9 通过（9s，仅图标弃用 warning） |
| 构建（APK） | 同上 `:app:assembleDebug` | ✅ v0.1.9 通过（9s），APK 13,660,411 字节 |
| 安装 | `adb install -r app/build/outputs/apk/debug/app-debug.apk` | 待确认 未执行（无设备授权） |
| 启动 | 桌面图标「沐云杪AI」 | 待确认 未执行 |
| 测试 | 无 | N/A |

## 环境要求

| 项 | 版本 | 依据 |
|---|---|---|
| JDK | 17（`C:/Users/admin/.jdks/jbr-17.0.14`） | 构建实测 |
| Gradle | 8.14（`C:/Users/admin/.gradle/wrapper/dists/gradle-8.14-all/...`） | 构建实测 |
| Android SDK | compileSdk 36；`local.properties` 指向本机 SDK | 构建实测 |

## 环境变量

无（API Key 存于应用 DataStore，不读环境变量）。

## 已知问题

| 现象 | 原因 | 绕过方式 |
|---|---|---|
| Kotlin DSL 报 `Expecting an element` | 误把 `#` 当注释 | `.gradle.kts` 用 `//` |
| 离线无法解析 icons-extended / okhttp 4.12 | 缓存缺元数据 | 用 core 图标 + 自绘图标；okhttp 5.1.0 |
| `expandVertically` 无 easing 参数 | Compose API | `animationSpec = tween(..., easing=...)` |
| 部分图标弃用 warning | Rounded.List / KeyboardArrowLeft | 可忽略或改 AutoMirrored |

## 部署 / 发布

| 方式 | 命令 | 产物 |
|---|---|---|
| 本地归档 | 复制 `app/build/outputs/apk/debug/app-debug.apk` | `e开发产物/测试版/a沐云杪AI-v0.1.9-20261216测试版.apk` |
| GitHub | 推送到 `Lqin469/MuyunMiaoAI` main；`gh release create v<版本> <apk> --prerelease` | Release 资产（测试版只留最新） |

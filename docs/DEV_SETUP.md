# 开发环境与 AI 快速初始化指南（v0.1.50）

> 目标：AI 或开发者拉取仓库后，运行一条命令即可确认/补齐环境并进入可开发状态；所有配置、依赖清单、模型/资源下载配置均随仓库提交，不依赖手工安装记忆。

## 1. 一键检查 / 初始化

```bash
# Linux / macOS / Git Bash（Windows）
bash scripts/bootstrap.sh

# 仅检查不构建；缺失时从配置的国内镜像自动下载
bash scripts/bootstrap.sh --check --skip-build
bash scripts/bootstrap.sh --download

# 仅校验 APK 内置资源（rootfs / proot / locamcp / 模型目录）是否完整
bash scripts/bootstrap.sh --verify-assets

# 刷新随仓库的模型元数据（models.dev → jsDelivr → GitHub Raw，失败回退内置）
bash scripts/bootstrap.sh --force-refresh-models
```

Windows 原生脚本：`scripts/bootstrap.ps1`，支持 `-Check` / `-Download` / `-VerifyAssets` / `-SkipBuild`，运行方式见脚本首行注释。

脚本行为：① 校验 `dev-env.json` 的 `requiredAssets`（rootfs、PRoot、LOCAmcp、模型目录）；② 探测 JDK 17；③ 探测 Gradle 8.14；④ 探测包含 `platforms/android-36` 的 Android SDK 并写入 `local.properties`；⑤ 校验模型/资源下载配置；⑥ 全部就绪后执行 `:app:compileDebugKotlin --offline`。缺失项给出 [MISS] 原因、镜像地址与修复命令；`--download` 会带重试与断点续传从镜像下载。

## 2. 统一配置文件

- `dev-env.json`：JDK / Gradle / Android SDK 版本与镜像列表、Gradle 仓库镜像与回退、依赖版本清单、模型元数据镜像/缓存/重试、必需资源列表、验证命令。
- `settings.gradle.kts`：已配置阿里云 Maven 镜像优先，`google()/mavenCentral()/gradlePluginPortal()` 兜底。
- `app/src/main/assets/config/model_sources.json`：应用运行时模型元数据拉取源（12h 缓存、每个源重试 2 次、失败回退内置 `assets/models.json` 与本地磁盘缓存）。
- `app/src/main/assets/models.json`：随 APK 与仓库分发的 models.dev 风格模型目录（46 个模型，含 `limit.context/input/output`、识图、思考档位、价格）。

## 3. 本机已验证命令

```bash
JAVA_HOME="C:/Users/admin/.jdks/jbr-17.0.14" \
  "C:/Users/admin/.gradle/wrapper/dists/gradle-8.14-all/8mguqc37c200i71ledpgw8n5m/gradle-8.14/bin/gradle" \
  :app:compileDebugKotlin --offline -Pandroid.overridePathCheck=true --console=plain
```

## 4. 运行期修复与降级

- **环境缺失检测**：`LinuxEnv.diagnosePrereqs/diagnose` 区分「架构不支持 / rootfs 资产缺失 / PRoot 库缺失 / 基础环境未初始化」；调用 `env_install`/`env_call` 前由 `ToolRegistry.preflight` 提前返回可操作提示，不再执行到一半失败。
- **下载重试/续传/回退**：`env_install` 的内置环境先测速选最快 Alpine 镜像（15 分钟缓存），失败且疑似网络/镜像原因时自动改用备用镜像重试；`installFromUrl` 对网络异常/429/5xx 自动重试 3 次、保留 `.part` 断点并用 `Range` 续传，取消时清理临时文件。模型元数据多源重试并回退缓存/内置目录。
- **工具调用链路**：`ToolRegistry` 统一别名归一、环境前置检测、异常降级与近似建议；同一轮内相同失败调用会被缓存跳过，避免模型反复触发同一失败工具。支持 `<DEV_CALL>` / `<<<DEV_CALL>>>` 等等价格式并始终只推荐一种格式。
- **完成判定**：仅当最终 AI 回复收到正常结束标记、内容非空、未截断，且 `MiaoStore.saveConversations` 持久化成功，才允许把本轮标为完成；截断（length/max_tokens）、中断、空正文或保存失败均不判定完成。

## 5. 参考项目源码位置（外部目录，只读参考）

| 项目 | 许可 | 本地源码目录 | 使用约束 |
|---|---|---|---|
| Aiqyll（13-Qyaill） | GPL-3.0 | `F:\AIzyqu\AIgzqu\13-Qyaill`（源码工作树 `f源码\13-Qyaill源码工作树`） | 可移植能力模块，移植文件顶部保留 SPDX + Source + Modified 注释并登记 `FUSION/PROVENANCE.md` |
| dsh-Go | AGPL-3.0 | `F:\AIzyqu\github项目源码\dsh-Go` | 仅参考设计/数值/曲线，不复制任何 `.dart` 代码 |

> 两个目录都在本工程之外，不随仓库提交；找参考实现时直接按上表路径查阅。

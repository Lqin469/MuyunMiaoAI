# 内置环境与统一工具目录

## 统一目录

AI 下载、登记的所有环境和工具都统一存放在：

```
Mychangwu/环境/
```

并同步记录到两个文件：

- `Mychangwu/环境/manifest.json`：机器可读的完整记录（名称、类型、环境、入口、来源、大小、安装时间、最近调用时间、sha256 摘要）。
- `Mychangwu/环境/工具清单.md`：人工可读的清单表格与内置环境列表。

## 四套内置环境

| key | 名称 | 内容 |
|---|---|---|
| android | Android 应用开发环境 | JDK 17、Kotlin、Android SDK 36、build-tools、adb、Gradle、aapt2/d8/apksigner/zipalign |
| quick | 快速开发工具环境 | Node.js / npm、Python 3、Git、curl、unzip，配合沙盒快速出网页与脚本 |
| reverse | 逆向开发环境 | apktool、jadx、baksmali/smali、dex2jar、unzip、aapt2；传入 APK 路径可列包内容 |
| compile | 编译 APK 与其他内容环境 | aapt2、javac、d8、zipalign、apksigner、bundletool、Gradle 编译链 |

在「设置 → 内置环境」或「全部功能 → 内置环境」中可一键安装内置环境、查看各环境工具组成和已装工具记录，并可逐项删除。

## AI 如何直接调用（不重复下载）

- `env_list`：先查内置环境与已安装记录（含统一目录占用）。
- `env_install`：
  - 安装内置环境：`env=android / quick / reverse / compile / all`；
  - 下载工具：`name` + `url`（支持重定向，单文件上限 150MB，下载后写入 manifest）；
  - 登记已有工具：`name` + `path`（把工作区文件复制到 `环境/<env>/` 并登记）。
  - 如果同来源或同名工具已存在，会直接复用记录，**不会重复下载**。
- `env_call`：直接调用已记录的环境/工具脚本，`name` 传环境 key 或工具名，`command` 作为参数传入；超时 30 秒，返回输出。
- `env_remove`：删除环境/工具文件与记录，释放空间（空间管理页同样可逐项删除）。

## 自定义删除

「设置 → 存储空间分析与清理」中的「内置环境与工具」区域会列出每一条已安装环境/工具及其占用，点击删除并确认后会清理对应目录/文件并同步更新清单。

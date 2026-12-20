# GitHub 发布手册

> 顺序不可调换：**先扫密钥 → 再补 .gitignore → 再定许可证 → 最后才 push**。
> 密钥一旦推上去，即使马上删除，也会留在历史和缓存里。

---

## 0. 发布前检查（三分钟，能省三天）

### 0.1 密钥扫描

```bash
# 扫常见密钥特征
grep -rInE "(api[_-]?key|secret|token|password|passwd|private[_-]?key|access[_-]?key)\s*[:=]\s*['\"][^'\"]{8,}" \
  --include="*.{js,ts,jsx,tsx,vue,py,go,java,php,rb,yml,yaml,json,env,properties}" . \
  | grep -v node_modules | head -30

# 是否有 .env 被跟踪
git ls-files | grep -E "(^|/)\.env($|\.)" 

# 高置信度模式
grep -rInE "(ghp_[A-Za-z0-9]{36}|github_pat_[A-Za-z0-9_]{20,}|sk-[A-Za-z0-9]{32,}|AKIA[0-9A-Z]{16}|xox[baprs]-)" . \
  | grep -v node_modules | head
```

命中任一：**停止发布**。

- 尚未提交 → 加入 `.gitignore`，从文件里删掉
- 已提交但未推 → `git rm --cached <file>`，改历史（见 §7）
- 已推送 → 改历史（§7）**并且立刻去平台轮换该密钥**（历史可被 fork/缓存，删不干净）

### 0.2 大文件

```bash
git ls-files -z | xargs -0 du -h 2>/dev/null | sort -rh | head -15
```

GitHub 单文件硬限制 100MB，超过 50MB 会警告。处理：

```bash
git lfs install
git lfs track "*.psd" "*.zip" "*.mp4" "assets/large/**"
git add .gitattributes
```

模型权重、数据集、构建产物 → 不进仓库，写进 README 的下载说明。

### 0.3 .gitignore

按技术栈选模板，至少包含：

```gitignore
# 依赖
node_modules/
.pnpm-store/
venv/
.venv/
__pycache__/
*.pyc

# 构建产物
dist/
build/
out/
.next/
target/
*.exe
*.dll

# 环境与密钥
.env
.env.*
!.env.example
*.pem
*.key
secrets.*

# 编辑器与系统
.idea/
.vscode/*
!.vscode/settings.json
.DS_Store
Thumbs.db

# 日志与临时
*.log
logs/
tmp/
.cache/

# 本地工具
.handoff/SESSIONS/*.local.md
```

注意：**`.handoff/` 本身要提交**（它是项目记忆），只忽略其中的临时文件。

`.env.example` 必须提交，里面只有 key 名和注释，没有值。

---

## 1. 认证方式（三选一）

### A. gh CLI（最省事）

```bash
gh auth login          # 选 GitHub.com → HTTPS → 浏览器登录
gh auth status         # 确认已登录
```

### B. Personal Access Token

GitHub → Settings → Developer settings → Personal access tokens → **Fine-grained tokens**

- 权限：`Contents: Read and write`、`Metadata: Read`（建仓库还需 `Administration: Read and write`）
- 有效期：短期（90 天内），用完即删
- 使用：

```bash
git remote add origin https://<用户名>:<token>@github.com/<用户名>/<仓库>.git
```

⚠️ 不要把带 token 的 URL 写进 `.git/config` 后提交或分享。更安全的是让 git 凭据管理器存：

```bash
git config --global credential.helper store   # 明文存储，仅限个人机器
```

### C. SSH

```bash
ssh-keygen -t ed25519 -C "you@example.com"
cat ~/.ssh/id_ed25519.pub        # 粘贴到 GitHub → Settings → SSH keys
ssh -T git@github.com            # 看到 "successfully authenticated"
git remote add origin git@github.com:<用户名>/<仓库>.git
```

---

## 2. 首次上传（本地已有代码，远端还没仓库）

```bash
cd <项目根>

# 1) 确认没有多套 git 历史
git status                     # 若报 "not a git repository" 则 init
git init                       # 已存在则跳过

# 2) 设身份（首次使用）
git config user.name  "你的名字"
git config user.email "you@example.com"

# 3) 先看要提交什么
git add -A
git status                     # 逐个确认，尤其 .env / 大文件 / 密钥

# 4) 首次提交
git commit -m "chore: 初始化仓库"

# 5) 建远端仓库（三选一）
gh repo create <仓库名> --private --source=. --remote=origin --push
# 或：先在网页上建空仓库（不要勾选 README/gitignore/LICENSE，避免首推冲突），再：
# git remote add origin <url> && git branch -M main && git push -u origin main

# 6) 确认
git remote -v && git log --oneline -1
```

**常见坑**：网页建仓时勾了 README → 远端有提交，直接 push 会 `rejected (fetch first)`。解决：

```bash
# rebase 不支持 --allow-unrelated-histories，必须先 fetch 再 merge
git fetch origin
git merge origin/main --allow-unrelated-histories -m "merge: 合并远端初始提交"
git push -u origin main
```

---

## 3. 接管已有仓库（clone 下来继续开发）

```bash
git clone <url> <目录>
cd <目录>
git log --oneline -5
git status

# 装依赖跑一遍，确认基线可运行（不要在不确认基线的情况下开始改）
```

若已有本地代码、远端也有代码，但两者无关：

```bash
git remote add origin <url>
git fetch origin
git checkout -b main --track origin/main   # 以远端为准
# 再把本地代码复制进来，作为一次提交
```

不要用 `git push -f` 覆盖别人的历史。

---

## 4. 基于开源项目做二次开发

```bash
# 方式一：fork（想给原项目提 PR）
gh repo fork <原仓库> --clone

# 方式二：克隆后改 remote（不打算回贡，纯自用）
git clone <原仓库> myproject
cd myproject
git remote rename origin upstream        # 原项目保留为 upstream，便于同步
git remote add origin <你的新仓库>
git push -u origin main
```

保留 `upstream` 的价值：半年后想同步原项目的修复，`git fetch upstream && git merge upstream/main` 即可。

**许可证提醒**：二次开发必须保留原 LICENSE 与版权声明，并在 README 注明"基于 X 修改"。GPL 项目二次开发后仍须 GPL。

---

## 5. 日常协作流程

```bash
# 开工前
git pull --rebase

# 建功能分支
git switch -c feat/order-export

# 提交（小而频繁，一次一件事）
git add <具体文件>        # 不要 git add -A 除非确认过 status
git commit -m "feat(export): 订单导出支持 CSV"

# 推送
git push -u origin feat/order-export

# 开 PR
gh pr create --fill --base main
```

### 提交信息规范

```
<type>(<scope>): <祈使句说明>

<为什么这么改，不是改了什么>

<关联 issue / 决策编号>
```

`type`：`feat | fix | refactor | perf | docs | test | chore | build | ci`

### 分支模型（小团队够用）

| 分支 | 用途 | 规则 |
|---|---|---|
| `main` | 随时可发布 | 保护，禁止直推，需 PR |
| `feat/*` | 功能 | 从 main 切出，合并后删除 |
| `fix/*` | 修复 | 同上 |
| `release/x.y` | 发布准备（可选） | 只收 bugfix |

---

## 6. 版本与发布

```bash
# 打标签（语义化版本）
git tag -a v1.0.0 -m "首个可用版本"
git push origin v1.0.0

# 用 gh 建 Release 并附产物
gh release create v1.0.0 ./dist/app.zip --title "v1.0.0" --notes-file CHANGELOG.md
```

版本号规则建议：`主.次.修订`；破坏性变更升主版本，新增功能升次版本，修 bug 升修订号。

---

## 7. 出问题了怎么救

### 7.1 密钥已经提交（未推）

```bash
# 单个文件从历史中移除
git filter-repo --path .env --invert-paths
# 或在最后一次提交里删掉
git rm --cached .env && echo ".env" >> .gitignore && git commit --amend --no-edit
```

### 7.2 密钥已经推送

```bash
pip install git-filter-repo
git filter-repo --path .env --invert-paths
git remote add origin <url>
git push --force --all
git push --force --tags
```

然后**立刻去平台轮换密钥**——历史可能已被 fork、被 CI 缓存、被爬虫抓取。改历史不等于安全。

同时通知协作者重新 clone（force push 后他们的本地历史会错乱）。

### 7.3 push 被拒

| 报错 | 原因 | 处理 |
|---|---|---|
| `rejected (fetch first)` | 远端有新提交 | `git pull --rebase` 再 push |
| `remote: Permission denied` | 无权限/token 过期 | 重设 remote 或重新认证 |
| `GH001: Large files detected` | 文件超 100MB | 用 LFS 或从历史移除 |
| `protected branch hook declined` | 分支受保护 | 走 PR，不要强推 |
| `fatal: refusing to merge unrelated histories` | 两套无关历史 | `--allow-unrelated-histories`（慎用，先备份） |

### 7.4 想撤销已推送的提交

```bash
# 安全：新增一个反向提交（推荐，不改历史）
git revert <commit>

# 危险：改写历史（仅限个人分支）
git reset --hard <commit> && git push --force-with-lease
```

`--force-with-lease` 比 `--force` 安全：若远端在你操作期间有新提交，会拒绝而不是覆盖。

---

## 8. 仓库设置建议（建完就配）

- **默认分支**：`main`
- **分支保护**：main 禁止直推、要求 PR、要求 CI 通过
- **Secret scanning / Dependabot**：打开
- **描述与 topics**：写清用途，方便检索
- **About → Website**：有演示地址就填
- **README**：至少包含"是什么 / 怎么跑 / 怎么贡献 / 许可证"四段

---

## 9. 发布清单

- [ ] 密钥扫描通过（含历史 `git log -p | grep` 抽查）
- [ ] `.gitignore` 生效（`git status` 里没有 `node_modules` / `.env` / `dist`）
- [ ] `.env.example` 已提交且无真实值
- [ ] LICENSE 已确定，与依赖许可证不冲突
- [ ] `THIRD-PARTY.md` / `NOTICE`（如适用）已生成
- [ ] README 有运行说明与截图
- [ ] 大文件走 LFS 或已排除
- [ ] 首次提交语义清晰（不要 "init" / "update" / "1"）
- [ ] 远端地址、默认分支正确
- [ ] 分支保护已开
- [ ] 打标签并创建 Release（对外发布的版本）
- [ ] `.handoff/STATE.json` 的 `git.remote` 已更新

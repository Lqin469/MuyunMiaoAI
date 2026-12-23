#!/usr/bin/env python3
"""Miao Agent: OpenAI-compatible tool-calling loop (stdlib only, no third-party deps).

运行模式（AGENT_RUN_MODE）：
  container（默认）：在 proot 容器内运行，/workspace 为共享根，文件工具直接读写 /workspace，shell 为容器内 bash。
  host：在 Termux 宿主机运行，文件工具映射到 HOST_APP（逻辑路径仍显示 /workspace），shell 经 ~/bin/agent-enter.sh 进容器。

凭据只从环境变量或 OPENAI_API_KEY_FILE 文件读取，不硬编码、不写日志。
"""
from __future__ import annotations

import json
import os
import posixpath
import random
import re
import shutil
import subprocess
import sys
import time
import urllib.error
import urllib.request
import uuid
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

LOGICAL_ROOT = "/workspace"
DEFAULT_CONFIG = "~/.config/miao-agent/agent.env"
DEFAULT_BASE_URL = "https://api.openai.com/v1"
PLACEHOLDER_MODEL = "REPLACE_WITH_MODEL_ID"
MAX_TOOL_OUTPUT = 20000


def utc_now() -> str:
    return datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def expand(value: str) -> str:
    return os.path.expanduser(os.path.expandvars(value.strip()))


def load_env_file(path: Path) -> dict[str, str]:
    """解析 KEY=VALUE 格式 env 文件；不支持 shell 命令执行，避免配置注入。"""
    result: dict[str, str] = {}
    if not path.is_file():
        return result
    try:
        for raw in path.read_text(encoding="utf-8").splitlines():
            line = raw.strip()
            if not line or line.startswith("#") or "=" not in line:
                continue
            key, val = line.split("=", 1)
            key = key.strip()
            val = val.strip()
            if not re.fullmatch(r"[A-Za-z_][A-Za-z0-9_]*", key):
                continue
            if len(val) >= 2 and val[0] == val[-1] and val[0] in ("'", '"'):
                val = val[1:-1]
            result[key] = val
    except OSError:
        return result
    return result


def redact(text: str) -> str:
    text = re.sub(r"sk-[A-Za-z0-9_\-]{8,}", "sk-***", text)
    text = re.sub(r"(?i)(authorization\s*[:=]\s*bearer\s+)\S+", r"\1***", text)
    return text


def resolve_host_app_default() -> Path:
    home = Path(os.environ.get("HOME") or "/data/data/com.termux/files/home")
    explicit = os.environ.get("HOST_APP") or os.environ.get("AGENT_WORKSPACE")
    if explicit:
        return Path(expand(explicit))
    original = Path("/storage/emulated/0/Mychangwu")
    shared = home / "storage" / "shared" / "Mychangwu"
    if original.is_dir() and os.access(original, os.W_OK):
        return original
    if shared.is_dir() and os.access(shared, os.W_OK):
        return shared
    return original if original.parent.is_dir() else shared


class Settings:
    def __init__(self, config_path: Path) -> None:
        file_values = load_env_file(config_path)
        # 环境变量优先于配置文件
        for key, val in file_values.items():
            os.environ.setdefault(key, expand(val))

        self.config_path = config_path
        self.run_mode = (os.environ.get("AGENT_RUN_MODE") or "container").strip().lower()
        if self.run_mode not in ("container", "host"):
            self.run_mode = "container"

        self.model = (os.environ.get("AGENT_MODEL") or PLACEHOLDER_MODEL).strip()
        self.base_url = (os.environ.get("OPENAI_BASE_URL") or DEFAULT_BASE_URL).strip().rstrip("/")
        if not self.base_url:
            self.base_url = DEFAULT_BASE_URL

        self.api_timeout = self._int("AGENT_API_TIMEOUT_SEC", 60, 5, 600)
        self.max_steps = self._int("AGENT_MAX_STEPS", 12, 1, 40)
        self.wall_timeout = self._int("AGENT_WALL_TIMEOUT_SEC", 600, 30, 7200)
        self.max_tokens = self._int("AGENT_MAX_TOKENS", 2048, 0, 32768)
        self.temperature = self._float("AGENT_TEMPERATURE", 0.2)
        self.shell_timeout = self._int("AGENT_SHELL_TIMEOUT_SEC", 120, 5, 300)
        self.allow_destructive = (os.environ.get("AGENT_ALLOW_DESTRUCTIVE") or "0").strip() in ("1", "true", "yes")
        self.max_tool_output = self._int("AGENT_MAX_TOOL_OUTPUT", MAX_TOOL_OUTPUT, 2000, 200000)

        home = Path(os.environ.get("HOME") or "/data/data/com.termux/files/home")
        self.session_dir = Path(expand(os.environ.get("AGENT_SESSION_DIR") or str(home / ".local/share/miao-agent/sessions")))
        self.log_file = Path(expand(os.environ.get("AGENT_LOG") or str(home / "ai_outputs/agent.log")))

        if self.run_mode == "host":
            self.workspace_host = resolve_host_app_default()
            self.entry = Path(expand(os.environ.get("AGENT_ENTRY") or str(home / "bin/agent-enter.sh")))
        else:
            self.workspace_host = Path("/workspace")
            self.entry = Path(expand(os.environ.get("AGENT_ENTRY") or str(home / "bin/agent-enter.sh")))

        self.api_key, self.api_key_error = self._load_api_key(home)

    def _int(self, key: str, default: int, low: int, high: int) -> int:
        raw = (os.environ.get(key) or "").strip()
        try:
            val = int(raw) if raw else default
        except ValueError:
            val = default
        return max(low, min(high, val))

    def _float(self, key: str, default: float) -> float:
        raw = (os.environ.get(key) or "").strip()
        try:
            return float(raw) if raw else default
        except ValueError:
            return default

    def _load_api_key(self, home: Path) -> tuple[str, str]:
        key = (os.environ.get("OPENAI_API_KEY") or "").strip()
        if key:
            return key, ""
        key_file_raw = os.environ.get("OPENAI_API_KEY_FILE") or str(home / ".config/miao-agent/api_key")
        key_file = Path(expand(key_file_raw))
        if not key_file.is_file():
            return "", f"未找到 API Key 文件：{key_file}（请写入你的 Key 并 chmod 600，或设置 OPENAI_API_KEY 环境变量）"
        try:
            key = key_file.read_text(encoding="utf-8").strip().splitlines()[0].strip() if key_file.stat().st_size > 0 else ""
        except OSError as exc:
            return "", f"读取 API Key 文件失败：{exc}"
        if not key or key.startswith("REPLACE_WITH") or key.startswith("YOUR_"):
            return "", f"API Key 仍是占位内容：{key_file}（请替换为真实 Key 并 chmod 600）"
        return key, ""

    def validate(self, need_model: bool = True) -> str | None:
        if need_model and (not self.model or self.model.startswith("REPLACE_WITH")):
            return (
                f"模型未配置：请编辑 {self.config_path}（或设置 AGENT_MODEL 环境变量），"
                f"把 AGENT_MODEL 从 {PLACEHOLDER_MODEL} 改成实际模型 ID。"
            )
        if not self.api_key:
            return self.api_key_error
        if self.run_mode == "host":
            if not self.entry.is_file() or not os.access(self.entry, os.X_OK):
                return f"host 模式需要可执行入口：{self.entry}（请先运行 setup-termux.sh 安装 agent-enter.sh）"
            if not self.workspace_host.is_dir():
                return f"host 模式共享根不存在：{self.workspace_host}"
        return None


def safe_log(settings: Settings, trace_id: str, event: str, data: dict[str, Any] | None = None) -> None:
    try:
        settings.log_file.parent.mkdir(parents=True, exist_ok=True)
        record = {"ts": utc_now(), "trace_id": trace_id, "event": event}
        if data:
            record.update(data)
        line = redact(json.dumps(record, ensure_ascii=False))
        with settings.log_file.open("a", encoding="utf-8") as fh:
            fh.write(line[:4000] + "\n")
    except OSError:
        pass


def logical_to_host(settings: Settings, logical: str) -> tuple[str, Path]:
    raw = (logical or ".").strip()
    if "\x00" in raw:
        raise ValueError("路径包含非法空字符")
    if raw == "":
        raw = "."
    if not raw.startswith("/"):
        norm = posixpath.normpath(posixpath.join(LOGICAL_ROOT, raw))
    else:
        norm = posixpath.normpath(raw)
    if norm != LOGICAL_ROOT and not norm.startswith(LOGICAL_ROOT + "/"):
        raise ValueError(f"路径越界：只能访问 {LOGICAL_ROOT} 下的内容（收到 {logical}）")
    rel = norm[len(LOGICAL_ROOT):].lstrip("/")
    root = settings.workspace_host.resolve()
    target = root / rel if rel else root
    # 防符号链接逃逸：对存在路径解析真实路径；不存在的目标检查其存在的最深父目录
    check = target
    while not check.exists() and check != root and check.parent != check:
        check = check.parent
    try:
        real = check.resolve()
        if real != root and root not in real.parents:
            raise ValueError(f"路径通过符号链接逃逸 {LOGICAL_ROOT}：{logical}")
    except OSError as exc:
        raise ValueError(f"路径无法解析：{logical}（{exc}）") from exc
    return norm, target


def tool_list_dir(settings: Settings, args: dict[str, Any]) -> str:
    logical, target = logical_to_host(settings, str(args.get("path") or "."))
    if not target.exists():
        return f"ERROR: 路径不存在：{logical}"
    if not target.is_dir():
        return f"ERROR: 不是目录：{logical}"
    limit = int(args.get("limit") or 300)
    limit = max(1, min(limit, 1000))
    entries = sorted(target.iterdir(), key=lambda p: (not p.is_dir(), p.name.lower()))
    lines = [f"目录 {logical}（{len(entries)} 项，最多显示 {limit} 项）："]
    for entry in entries[:limit]:
        try:
            if entry.is_dir():
                lines.append(f"[DIR]  {entry.name}/")
            else:
                lines.append(f"[FILE] {entry.name}  {entry.stat().st_size} bytes")
        except OSError:
            lines.append(f"[?]    {entry.name}")
    if len(entries) > limit:
        lines.append(f"……其余 {len(entries) - limit} 项未显示")
    return "\n".join(lines)


def tool_read_file(settings: Settings, args: dict[str, Any]) -> str:
    logical, target = logical_to_host(settings, str(args.get("path") or ""))
    if not target.is_file():
        return f"ERROR: 文件不存在：{logical}"
    limit = int(args.get("max_chars") or 12000)
    limit = max(500, min(limit, 60000))
    size = target.stat().st_size
    if size > 5_000_000:
        return f"ERROR: 文件过大（{size} bytes），请用 exec_shell 配合 head/sed 分段读取：{logical}"
    raw = target.read_bytes()
    if b"\x00" in raw[:4096]:
        return f"ERROR: 疑似二进制文件（{size} bytes），请用 exec_shell 运行 file / unzip -l / apk 工具分析：{logical}"
    text = raw.decode("utf-8", errors="replace")
    if len(text) > limit:
        return f"文件 {logical}（共 {len(text)} 字符，显示前 {limit} 字符）：\n" + text[:limit] + "\n…（已截断）"
    return f"文件 {logical}（共 {len(text)} 字符）：\n" + text


def tool_write_file(settings: Settings, args: dict[str, Any]) -> str:
    logical, target = logical_to_host(settings, str(args.get("path") or ""))
    if not target.parent.exists() and not target.parent.is_dir():
        target.parent.mkdir(parents=True, exist_ok=True)
    content = args.get("content")
    if not isinstance(content, str):
        return "ERROR: content 必须是字符串"
    if b"\x00" in content.encode("utf-8", errors="ignore"):
        return "ERROR: content 不能包含 NUL 字节"
    tmp = target.with_name(f".{target.name}.tmp.{os.getpid()}")
    try:
        tmp.write_text(content, encoding="utf-8")
        os.replace(tmp, target)
    except OSError as exc:
        try:
            if tmp.exists():
                tmp.unlink()
        except OSError:
            pass
        return f"ERROR: 写入失败：{exc}"
    return f"OK: 已写入 {logical}（{len(content.encode('utf-8'))} bytes，{content.count(chr(10)) + 1} 行）"


DESTRUCTIVE_RE = re.compile(
    r"(rm\s+-[^\n;|&]*[rf]|mkfs(\.|\s)|dd\s+if=|:\(\)\s*\{|>\s*/dev/sd|chmod\s+-R\s+777\s+/|(^|[;&|]\s*)(reboot|shutdown|poweroff|halt)(\s|$))",
    re.IGNORECASE,
)


def run_shell(settings: Settings, command: str, timeout_sec: int) -> tuple[int, str, str]:
    timeout_sec = max(5, min(timeout_sec, 300))
    env = os.environ.copy()
    env["TERM"] = "dumb"
    if settings.run_mode == "host":
        full_cmd = "cd /workspace 2>/dev/null || exit 1\n" + command
        proc = subprocess.run(
            [str(settings.entry), "--command", full_cmd],
            capture_output=True,
            text=True,
            errors="replace",
            timeout=timeout_sec,
            env=env,
        )
    else:
        proc = subprocess.run(
            ["bash", "-lc", command],
            cwd=str(settings.workspace_host),
            capture_output=True,
            text=True,
            errors="replace",
            timeout=timeout_sec,
            env=env,
        )
    return proc.returncode, proc.stdout or "", proc.stderr or ""


def clip(text: str, limit: int) -> str:
    if len(text) <= limit:
        return text
    head = limit * 2 // 3
    tail = limit - head
    return text[:head] + f"\n…（省略 {len(text) - limit} 字符）…\n" + text[-tail:]


def tool_exec_shell(settings: Settings, args: dict[str, Any], trace_id: str) -> str:
    command = str(args.get("command") or "").strip()
    if not command:
        return "ERROR: command 为空"
    if DESTRUCTIVE_RE.search(command) and not settings.allow_destructive:
        safe_log(settings, trace_id, "shell_blocked", {"command": clip(command, 300)})
        return (
            "ERROR: 命令被安全策略拦截（疑似破坏性操作）。当前不允许自动执行 rm -rf / mkfs / dd / 重启 等操作；"
            "确需执行请由用户在配置中设置 AGENT_ALLOW_DESTRUCTIVE=1 后人工确认运行。"
        )
    try:
        timeout_sec = int(args.get("timeout_sec") or settings.shell_timeout)
    except (TypeError, ValueError):
        timeout_sec = settings.shell_timeout
    timeout_sec = max(5, min(timeout_sec, 300))
    safe_log(settings, trace_id, "shell_exec", {"mode": settings.run_mode, "timeout": timeout_sec, "command": clip(command, 500)})
    started = time.monotonic()
    try:
        code, out, err = run_shell(settings, command, timeout_sec)
    except subprocess.TimeoutExpired:
        return f"ERROR: 命令执行超时（>{timeout_sec}s），已终止：{clip(command, 200)}"
    except OSError as exc:
        return f"ERROR: 无法执行命令：{exc}"
    elapsed = time.monotonic() - started
    result = [f"exit_code={code} elapsed={elapsed:.2f}s timeout={timeout_sec}s"]
    if out:
        result.append("--- stdout ---\n" + clip(out, settings.max_tool_output // 2))
    if err:
        result.append("--- stderr ---\n" + clip(err, settings.max_tool_output // 2))
    if not out and not err:
        result.append("（无输出）")
    safe_log(settings, trace_id, "shell_done", {"exit_code": code, "elapsed_ms": int(elapsed * 1000)})
    return "\n".join(result)


TOOLS_SPEC: list[dict[str, Any]] = [
    {
        "type": "function",
        "function": {
            "name": "list_dir",
            "description": "列出 /workspace 下某个目录的内容（名称、类型、大小）。",
            "parameters": {
                "type": "object",
                "properties": {
                    "path": {"type": "string", "description": "相对 /workspace 的路径，默认 ."},
                    "limit": {"type": "integer", "description": "最多显示条数，默认 300"},
                },
                "additionalProperties": False,
            },
        },
    },
    {
        "type": "function",
        "function": {
            "name": "read_file",
            "description": "读取 /workspace 下的文本文件（自动拒绝二进制/超大文件）。",
            "parameters": {
                "type": "object",
                "properties": {
                    "path": {"type": "string", "description": "相对 /workspace 的文件路径，例如 output/test.txt"},
                    "max_chars": {"type": "integer", "description": "最多读取字符数，默认 12000"},
                },
                "required": ["path"],
                "additionalProperties": False,
            },
        },
    },
    {
        "type": "function",
        "function": {
            "name": "write_file",
            "description": "写入/覆盖 /workspace 下的文本文件（自动创建父目录，原子替换）。产物请写到 output/ 下。",
            "parameters": {
                "type": "object",
                "properties": {
                    "path": {"type": "string", "description": "相对 /workspace 的文件路径，例如 output/result.md"},
                    "content": {"type": "string", "description": "完整文件内容"},
                },
                "required": ["path", "content"],
                "additionalProperties": False,
            },
        },
    },
    {
        "type": "function",
        "function": {
            "name": "exec_shell",
            "description": "在容器内 /workspace 目录执行 shell 命令（可用 bash、python3、cat、grep、sed 等）。",
            "parameters": {
                "type": "object",
                "properties": {
                    "command": {"type": "string", "description": "要执行的 shell 命令"},
                    "timeout_sec": {"type": "integer", "description": "超时秒数（5-300，默认 120）"},
                },
                "required": ["command"],
                "additionalProperties": False,
            },
        },
    },
]

SYSTEM_PROMPT = """你是部署在无 Root Android 的 proot 容器里的 AI 开发助手。
工作区固定在 /workspace（宿主机共享根 /storage/emulated/0/Mychangwu 或 $HOME/storage/shared/Mychangwu 的绑定）。
规则：
1. 只能通过提供的工具读写 /workspace 内的文件与执行容器内 shell；不要访问 /workspace 之外的宿主机路径。
2. 交付产物统一写入 /workspace/output/ 下；写完大文件可执行 `touch /workspace/output/<文件名>.done` 触发同步脚本立即归档（同步脚本不会删除源文件）。
3. 需要读取/处理文件时先用 list_dir/read_file；执行命令用 exec_shell（工作目录默认为 /workspace）。
4. 不要臆造文件存在或命令成功；以工具返回为准。破坏性命令会被安全策略拒绝。
5. 任务完成后用简洁中文总结：写入了哪些产物路径、执行结果如何。"""


def post_chat_completion(settings: Settings, messages: list[dict[str, Any]], trace_id: str) -> dict[str, Any]:
    url = settings.base_url
    if not url.endswith("/chat/completions"):
        url = url + "/chat/completions"
    payload: dict[str, Any] = {
        "model": settings.model,
        "messages": messages,
        "tools": TOOLS_SPEC,
        "tool_choice": "auto",
    }
    if settings.max_tokens > 0:
        payload["max_tokens"] = settings.max_tokens
    if settings.temperature >= 0:
        payload["temperature"] = settings.temperature
    body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
    headers = {
        "Authorization": f"Bearer {settings.api_key}",
        "Content-Type": "application/json",
        "User-Agent": "miao-agent/1.0",
    }
    last_error: Exception | None = None
    for attempt in range(3):
        req = urllib.request.Request(url, data=body, headers=headers, method="POST")
        try:
            safe_log(settings, trace_id, "api_request", {"attempt": attempt + 1, "model": settings.model, "base_url": settings.base_url})
            with urllib.request.urlopen(req, timeout=settings.api_timeout) as resp:
                raw = resp.read().decode("utf-8", errors="replace")
            data = json.loads(raw)
            if not isinstance(data, dict) or not data.get("choices"):
                raise ValueError("模型响应缺少 choices 字段")
            return data
        except urllib.error.HTTPError as exc:
            err_body = ""
            try:
                err_body = exc.read().decode("utf-8", errors="replace")[:800]
            except Exception:
                pass
            last_error = RuntimeError(f"HTTP {exc.code}: {redact(err_body)}")
            if exc.code not in (408, 409, 425, 429, 500, 502, 503, 504) or attempt == 2:
                break
        except (urllib.error.URLError, TimeoutError, OSError, ValueError, json.JSONDecodeError) as exc:
            last_error = exc if isinstance(exc, Exception) else RuntimeError(str(exc))
            if attempt == 2:
                break
        delay = (1.5 * (2 ** attempt)) + random.uniform(0.0, 0.4)
        safe_log(settings, trace_id, "api_retry", {"attempt": attempt + 1, "delay_sec": round(delay, 2), "error": clip(str(last_error), 300)})
        time.sleep(delay)
    raise RuntimeError(f"模型调用失败（已重试 3 次）：{last_error}")


def execute_tool(settings: Settings, name: str, args: dict[str, Any], trace_id: str) -> str:
    try:
        if name == "list_dir":
            return tool_list_dir(settings, args)
        if name == "read_file":
            return tool_read_file(settings, args)
        if name == "write_file":
            return tool_write_file(settings, args)
        if name == "exec_shell":
            return tool_exec_shell(settings, args, trace_id)
        return f"ERROR: 未知工具 {name}"
    except ValueError as exc:
        return f"ERROR: {exc}"
    except Exception as exc:  # 工具异常回传给模型，而不是让循环崩溃
        return f"ERROR: 工具执行异常：{type(exc).__name__}: {exc}"


def append_transcript(path: Path, record: dict[str, Any]) -> None:
    try:
        path.parent.mkdir(parents=True, exist_ok=True, mode=0o700)
        with path.open("a", encoding="utf-8") as fh:
            fh.write(redact(json.dumps(record, ensure_ascii=False)) + "\n")
        try:
            os.chmod(path, 0o600)
        except OSError:
            pass
    except OSError:
        pass


def parse_args(argv: list[str]) -> tuple[Path, str, list[str]]:
    config_raw = os.environ.get("AGENT_CONFIG_FILE") or DEFAULT_CONFIG
    rest: list[str] = []
    i = 0
    while i < len(argv):
        arg = argv[i]
        if arg in ("-h", "--help"):
            print("用法: agent_openai_tools.py [--config FILE] [任务文本...]")
            print("无任务参数时从 stdin 读取；配置见 ~/.config/miao-agent/agent.env")
            sys.exit(0)
        if arg == "--config" and i + 1 < len(argv):
            config_raw = argv[i + 1]
            i += 2
            continue
        if arg == "--print-config":
            rest.append("__PRINT_CONFIG__")
            i += 1
            continue
        rest.append(arg)
        i += 1
    return Path(expand(config_raw)), "", rest


def main(argv: list[str]) -> int:
    config_path, _, args = parse_args(argv)
    settings = Settings(config_path)
    trace_id = f"run-{datetime.now().strftime('%Y%m%d-%H%M%S')}-{uuid.uuid4().hex[:8]}"

    if "__PRINT_CONFIG__" in args:
        print(f"config={settings.config_path}")
        print(f"run_mode={settings.run_mode} workspace_host={settings.workspace_host} entry={settings.entry}")
        print(f"model={settings.model} base_url={settings.base_url} max_steps={settings.max_steps} wall_timeout={settings.wall_timeout}s")
        print(f"api_key_configured={'yes' if settings.api_key else 'no'} session_dir={settings.session_dir} log={settings.log_file}")
        return 0

    error = settings.validate(need_model=True)
    if error:
        print(f"配置错误：{error}", file=sys.stderr)
        return 2

    prompt = " ".join(args).strip()
    if not prompt:
        if not sys.stdin.isatty():
            prompt = sys.stdin.read().strip()
        else:
            try:
                prompt = input("任务> ").strip()
            except EOFError:
                prompt = ""
    if not prompt:
        print("错误：没有提供任务文本。用法：agent_openai_tools.py \"你的任务\" 或通过 stdin 输入", file=sys.stderr)
        return 2

    session_file = settings.session_dir / f"{trace_id}.jsonl"
    try:
        settings.log_file.parent.mkdir(parents=True, exist_ok=True)
    except OSError:
        pass

    messages: list[dict[str, Any]] = [
        {"role": "system", "content": SYSTEM_PROMPT},
        {"role": "user", "content": prompt},
    ]
    append_transcript(session_file, {"ts": utc_now(), "trace_id": trace_id, "role": "user", "content": prompt})
    safe_log(settings, trace_id, "run_start", {"mode": settings.run_mode, "model": settings.model, "steps": settings.max_steps})

    deadline = time.monotonic() + settings.wall_timeout
    for step in range(1, settings.max_steps + 1):
        if time.monotonic() >= deadline:
            print(f"已到达墙钟上限 {settings.wall_timeout}s，终止（trace_id={trace_id}）", file=sys.stderr)
            safe_log(settings, trace_id, "wall_timeout", {"step": step})
            return 3
        try:
            response = post_chat_completion(settings, messages, trace_id)
        except Exception as exc:
            print(f"模型调用失败：{redact(str(exc))}", file=sys.stderr)
            safe_log(settings, trace_id, "api_error", {"error": clip(redact(str(exc)), 500)})
            return 4

        choice = response["choices"][0]
        message = choice.get("message") or {}
        content = message.get("content")
        tool_calls = message.get("tool_calls") or []
        assistant_record: dict[str, Any] = {"role": "assistant"}
        if content is not None:
            assistant_record["content"] = content
        if tool_calls:
            # 保留协议要求的 tool_calls 结构
            assistant_record["tool_calls"] = [
                {
                    "id": tc.get("id") or f"call_{uuid.uuid4().hex[:12]}",
                    "type": tc.get("type") or "function",
                    "function": {
                        "name": (tc.get("function") or {}).get("name") or "",
                        "arguments": (tc.get("function") or {}).get("arguments") or "{}",
                    },
                }
                for tc in tool_calls
            ]
            if "id" not in tool_calls[0]:
                for idx, tc in enumerate(tool_calls):
                    assistant_record["tool_calls"][idx]["id"] = f"call_{uuid.uuid4().hex[:12]}"
        else:
            assistant_record["content"] = content or ""
        messages.append(assistant_record)
        append_transcript(session_file, {"ts": utc_now(), "trace_id": trace_id, "step": step, "message": assistant_record})
        safe_log(settings, trace_id, "assistant_step", {"step": step, "tool_calls": len(assistant_record.get("tool_calls") or [])})

        if not assistant_record.get("tool_calls"):
            final_text = (content or "").strip()
            print(final_text if final_text else "（模型未返回正文）")
            safe_log(settings, trace_id, "run_done", {"status": "completed", "step": step})
            return 0

        for tc in assistant_record["tool_calls"]:
            fn = tc["function"]
            name = fn["name"]
            raw_args = fn.get("arguments") or "{}"
            try:
                parsed = json.loads(raw_args) if isinstance(raw_args, str) else raw_args
                if not isinstance(parsed, dict):
                    raise ValueError("arguments 不是 JSON 对象")
            except (ValueError, json.JSONDecodeError) as exc:
                result = f"ERROR: 工具参数 JSON 解析失败：{exc}；原始参数={clip(str(raw_args), 300)}"
                parsed = {}
            else:
                result = execute_tool(settings, name, parsed, trace_id)
            messages.append({"role": "tool", "tool_call_id": tc["id"], "name": name, "content": result})
            append_transcript(session_file, {
                "ts": utc_now(), "trace_id": trace_id, "step": step, "role": "tool",
                "tool_call_id": tc["id"], "name": name, "arguments": parsed, "result": clip(result, 4000),
            })
            safe_log(settings, trace_id, "tool_result", {"step": step, "tool": name, "result_preview": clip(result, 300)})

    print(f"达到最大步数 {settings.max_steps}，任务未完成，已停止（trace_id={trace_id}，会话记录：{session_file}）", file=sys.stderr)
    safe_log(settings, trace_id, "max_steps", {"steps": settings.max_steps})
    return 3


if __name__ == "__main__":
    try:
        sys.exit(main(sys.argv[1:]))
    except KeyboardInterrupt:
        print("\n已中断", file=sys.stderr)
        sys.exit(130)

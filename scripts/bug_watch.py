#!/usr/bin/env python3
"""Automated Bug-Watch bot for NothingTube (GitHub Actions)."""

from __future__ import annotations

import json
import os
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path
from typing import Any

ROOT = Path(os.environ.get("GITHUB_WORKSPACE") or ".").resolve()
EVENT_NAME = os.environ.get("GITHUB_EVENT_NAME", "local")
EVENT_PATH = os.environ.get("GITHUB_EVENT_PATH", "")
REPO = os.environ.get("GITHUB_REPOSITORY", "")
REF_NAME = os.environ.get("GITHUB_REF_NAME", "")
REF_TYPE = os.environ.get("GITHUB_REF_TYPE", "")
SHA = os.environ.get("GITHUB_SHA", "")
SERVER_URL = os.environ.get("GITHUB_SERVER_URL", "https://github.com").rstrip("/")
RUN_ID = os.environ.get("GITHUB_RUN_ID", "")
GH_TOKEN = os.environ.get("GITHUB_TOKEN", "")
TG_TOKEN = os.environ.get("TELEGRAM_BOT_TOKEN", "").strip()
TG_CHAT_ID = os.environ.get("TELEGRAM_CHAT_ID", "").strip()
TEST_NOTIFY = os.environ.get("TEST_NOTIFY", "false").lower() == "true"
CHECK_NETWORK = os.environ.get("CHECK_NETWORK", "auto").lower()

BOT_LABEL = "bug-watch"
SECRET_PATTERNS = [
    ("Telegram Bot Token", re.compile(r"\b\d{8,10}:[A-Za-z0-9_-]{35}\b")),
    ("GitHub Token", re.compile(r"\b(?:ghp|gho|ghu|ghs|ghr)_[A-Za-z0-9]{30,}\b")),
    ("Google API Key", re.compile(r"\bAIza[0-9A-Za-z_-]{35}\b")),
    ("Firebase Secret-like", re.compile(r"FIREBASE_AUTH_SECRET\s*=\s*['\"]?[A-Za-z0-9]{24,}")),
]
REDACT_RE = re.compile(
    r"(\b\d{8,10}:[A-Za-z0-9_-]{35}\b|\b(?:ghp|gho|ghu|ghs|ghr)_[A-Za-z0-9]{30,}\b|\bAIza[0-9A-Za-z_-]{35}\b)"
)
ERROR_LINE_RE = re.compile(
    r"(^e:\s|FAILURE:|What went wrong|Execution failed for task|Compilation error|"
    r"Unresolved reference|Type mismatch|Syntax error|JSON\.parse|::error::|"
    r"Could not resolve|BUILD FAILED|panic:|FATAL EXCEPTION|OutOfMemoryError)",
    re.IGNORECASE,
)


def redact(text: str) -> str:
    return REDACT_RE.sub("[REDACTED]", text)


def strip_kotlin_comments(src: str) -> str:
    """Strip // and /* */ comments while keeping string literals intact."""
    out: list[str] = []
    i, n = 0, len(src)
    in_line = in_block = in_str = in_raw = False
    while i < n:
        ch = src[i]
        nxt = src[i + 1] if i + 1 < n else ""
        if in_line:
            if ch == "\n":
                in_line = False
                out.append(ch)
            i += 1
        elif in_block:
            if ch == "*" and nxt == "/":
                in_block = False
                i += 2
            else:
                if ch == "\n":
                    out.append(ch)
                i += 1
        elif in_raw:
            if src[i : i + 3] == '"""':
                in_raw = False
                out.append('"""')
                i += 3
            else:
                out.append(ch)
                i += 1
        elif in_str:
            if ch == "\\" and i + 1 < n:
                out.append(src[i : i + 2])
                i += 2
            else:
                out.append(ch)
                if ch == '"':
                    in_str = False
                i += 1
        else:
            if ch == "/" and nxt == "/":
                in_line = True
                i += 2
            elif ch == "/" and nxt == "*":
                in_block = True
                i += 2
            elif src[i : i + 3] == '"""':
                in_raw = True
                out.append('"""')
                i += 3
            elif ch == '"':
                in_str = True
                out.append(ch)
                i += 1
            else:
                out.append(ch)
                i += 1
    return "".join(out)


def load_event() -> dict[str, Any]:
    if EVENT_PATH and Path(EVENT_PATH).exists():
        try:
            return json.loads(Path(EVENT_PATH).read_text(encoding="utf-8", errors="replace"))
        except Exception:
            return {}
    return {}


def http_request(
    url: str,
    method: str = "GET",
    headers: dict[str, str] | None = None,
    json_body: dict[str, Any] | None = None,
    timeout: int = 15,
) -> tuple[int, str]:
    hdrs = {"User-Agent": "NothingTube-BugWatch/1.0"}
    if headers:
        hdrs.update(headers)
    data = None
    if json_body is not None:
        data = json.dumps(json_body, ensure_ascii=False).encode("utf-8")
        hdrs.setdefault("Content-Type", "application/json")
    req = urllib.request.Request(url, data=data, headers=hdrs, method=method)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            return resp.status, resp.read(2_000_000).decode("utf-8", errors="replace")
    except urllib.error.HTTPError as e:
        raw = e.read(500_000) if e.fp else b""
        return e.code, raw.decode("utf-8", errors="replace")
    except Exception as e:
        return 0, f"{type(e).__name__}: {e}"


def gh_api(path: str, method: str = "GET", body: dict[str, Any] | None = None) -> tuple[int, Any]:
    if not REPO or not GH_TOKEN:
        return 0, None
    code, text = http_request(
        f"https://api.github.com/repos/{REPO}{path}",
        method=method,
        headers={
            "Authorization": f"Bearer {GH_TOKEN}",
            "Accept": "application/vnd.github+json",
            "X-GitHub-Api-Version": "2022-11-28",
        },
        json_body=body,
        timeout=20,
    )
    if text.strip().startswith(("{", "[")):
        try:
            return code, json.loads(text)
        except Exception:
            pass
    return code, text


def gh_extract_job_errors(job_id: int) -> list[str]:
    """Stream job logs (stripping Authorization on redirect) and keep error lines."""
    if not REPO or not GH_TOKEN:
        return []
    url = f"https://api.github.com/repos/{REPO}/actions/jobs/{job_id}/logs"

    class _StripAuthRedirect(urllib.request.HTTPRedirectHandler):
        def redirect_request(self, req, fp, code, msg, headers, newurl):
            nr = urllib.request.Request(newurl, method="GET")
            nr.add_header("User-Agent", "NothingTube-BugWatch/1.0")
            return nr

    req = urllib.request.Request(
        url,
        headers={
            "User-Agent": "NothingTube-BugWatch/1.0",
            "Authorization": f"Bearer {GH_TOKEN}",
            "Accept": "application/vnd.github+json",
            "X-GitHub-Api-Version": "2022-11-28",
        },
    )
    matched: list[str] = []
    seen: set[str] = set()
    bytes_read = 0
    try:
        opener = urllib.request.build_opener(_StripAuthRedirect)
        with opener.open(req, timeout=30) as resp:
            for raw_line in resp:
                bytes_read += len(raw_line)
                if bytes_read > 20_000_000:
                    break
                line = raw_line.decode("utf-8", errors="replace")
                cleaned = re.sub(r"^\d{4}-\d{2}-\d{2}T[\d:.]+Z\s?", "", line).strip()
                if ERROR_LINE_RE.search(cleaned):
                    safe = redact(cleaned)[:220]
                    if safe not in seen:
                        seen.add(safe)
                        matched.append(safe)
                        if len(matched) > 60:
                            old = matched.pop(0)
                            seen.discard(old)
    except Exception:
        return []
    return matched[-18:]


def check_gradle_and_changelog(findings: list[dict[str, str]]) -> dict[str, str]:
    info: dict[str, str] = {}
    gradle_path = ROOT / "app" / "build.gradle.kts"
    if not gradle_path.exists():
        findings.append({
            "severity": "ERROR",
            "title": "Не найден app/build.gradle.kts",
            "detail": "Не удалось проверить versionCode и versionName.",
        })
        return info

    src = gradle_path.read_text(encoding="utf-8", errors="replace")
    m_code = re.search(r"versionCode\s*=\s*(\d+)", src)
    m_name = re.search(r'versionName\s*=\s*"([^"]+)"', src)
    if not m_code or not m_name:
        findings.append({
            "severity": "ERROR",
            "title": "В app/build.gradle.kts не найдены versionCode/versionName",
            "detail": "Проверь блок defaultConfig в app/build.gradle.kts.",
        })
        return info

    ver_code, ver_name = m_code.group(1), m_name.group(1)
    info["versionCode"], info["versionName"] = ver_code, ver_name

    if EVENT_NAME == "push" and REF_TYPE == "tag" and REF_NAME.startswith("v"):
        tag_ver = REF_NAME.lstrip("vV")
        if tag_ver != ver_name:
            findings.append({
                "severity": "ERROR",
                "title": f"Рассинхрон тега {REF_NAME} и versionName {ver_name}",
                "detail": f'Тег указывает на {tag_ver}, а в app/build.gradle.kts прописан versionName="{ver_name}" (versionCode={ver_code}).',
            })

    cl_path = ROOT / "CHANGELOG.md"
    if cl_path.exists():
        cl = cl_path.read_text(encoding="utf-8", errors="replace")
        if not re.search(rf"(?mi)^##\s*\[?v?{re.escape(ver_name)}\]?(?:\s|$)", cl):
            findings.append({
                "severity": "WARN",
                "title": f"Нет секции для {ver_name} в CHANGELOG.md",
                "detail": f"Релиз на GitHub может не найти заметки для версии {ver_name} (добавь заголовок `## [v{ver_name}]`).",
            })
    else:
        findings.append({
            "severity": "WARN",
            "title": "Отсутствует CHANGELOG.md",
            "detail": "Release workflow не сможет подтянуть описание релиза.",
        })
    return info


def check_json_and_yaml(findings: list[dict[str, str]]) -> None:
    skip_dirs = {".git", ".gradle", "build", ".patcher_backups"}
    for path in ROOT.rglob("*.json"):
        if any(part in skip_dirs for part in path.parts):
            continue
        rel = path.relative_to(ROOT).as_posix()
        try:
            json.loads(path.read_text(encoding="utf-8", errors="replace"))
        except Exception as e:
            findings.append({"severity": "ERROR", "title": f"Сломанный JSON: {rel}", "detail": str(e)})

    wf_dir = ROOT / ".github" / "workflows"
    if wf_dir.exists():
        for wf in sorted(wf_dir.glob("*.y*ml")):
            rel = wf.relative_to(ROOT).as_posix()
            for idx, line in enumerate(wf.read_text(encoding="utf-8", errors="replace").splitlines(), 1):
                if "\t" in line[: len(line) - len(line.lstrip())]:
                    findings.append({
                        "severity": "ERROR",
                        "title": f"Табуляция в отступе YAML: {rel}:{idx}",
                        "detail": "GitHub Actions YAML требует пробелы вместо табов.",
                    })
                    break


def check_nothingtube_regressions(findings: list[dict[str, str]]) -> None:
    app_pkg = ROOT / "app" / "src" / "main" / "java" / "com" / "nothingtube" / "app"
    data_dir = app_pkg / "data"
    ui_comp = app_pkg / "ui" / "components"

    def read_clean(path: Path) -> str:
        return strip_kotlin_comments(path.read_text(encoding="utf-8", errors="replace")) if path.exists() else ""

    yt_repo = read_clean(data_dir / "YouTubeRepository.kt")
    if yt_repo:
        if re.search(r"allowAuthInjection\.set\(\s*(?:true|useAuth)\s*\)", yt_repo):
            findings.append({
                "severity": "ERROR",
                "title": "Регрессия NewPipe: allowAuthInjection включён",
                "detail": "В YouTubeRepository.kt найдено `allowAuthInjection.set(true/useAuth)` — YouTube отвечает HTTP 400 на мобильных запросах NewPipe с веб-куками.",
            })
        m_fn = re.search(r"fun\s+shouldStartWebImmediately\s*\([^)]*\)[^{]*\{(.*?)(?=\n\s*fun\s|\Z)", yt_repo, flags=re.S)
        if m_fn and re.search(r"consecutiveDirectFailures\s*>=\s*1\b", m_fn.group(1)):
            findings.append({
                "severity": "WARN",
                "title": "Рискованный откат в WebView после 1 сбоя",
                "detail": "В shouldStartWebImmediately() срабатывание при `consecutiveDirectFailures >= 1` может надолго отключать прямые потоки.",
            })
        m_rt = re.search(r"raceTimeoutMs\s*=\s*when\s*\{([^}]+)\}", yt_repo, flags=re.S)
        if m_rt:
            for val in re.findall(r"->\s*(\d[\d_]*)L", m_rt.group(1)):
                num = int(val.replace("_", ""))
                if num < 4000:
                    findings.append({
                        "severity": "WARN",
                        "title": f"Слишком короткий таймаут гонки ({num} мс)",
                        "detail": "В YouTubeRepository.kt raceTimeoutMs < 4000 мс — резервный Invidious/NewPipe может не успеть ответить.",
                    })
                    break
        if "isDirectGoogleVideoUrl" not in yt_repo:
            findings.append({
                "severity": "WARN",
                "title": "Нет приоритета прямых googlevideo URL в loadDownloadQualities",
                "detail": "Офлайн-загрузки могут получать прокси-ссылки Invidious (local=true), которые часто возвращают HTTP 503.",
            })

    inv = read_clean(data_dir / "InvidiousFallback.kt")
    if inv:
        m_parse = re.search(r"fun\s+parseInvidiousResponse\s*\(", inv)
        if m_parse:
            tail = inv[m_parse.start() : m_parse.start() + 8000]
            end_next = tail.find("\n    private fun ", 20)
            if end_next > 0:
                tail = tail[:end_next]
            if re.search(r"isStreamReachable\s*\(", tail):
                findings.append({
                    "severity": "WARN",
                    "title": "Блокирующая проверка потока в InvidiousFallback.kt",
                    "detail": "Найден синхронный `isStreamReachable(...)` вместо отменяемого `isStreamReachableFast(...)`.",
                })

    updater = read_clean(data_dir / "AppUpdater.kt")
    if updater and re.search(r"apkDigests\.isEmpty\(\)\s*\|\|\s*curDigests\.isEmpty\(\)\s*\|\|\s*apkDigests\.intersect", updater):
        findings.append({
            "severity": "ERROR",
            "title": "Регрессия OTA: ложная блокировка пустой подписи",
            "detail": "В AppUpdater.kt снова блокируется установка, когда прошивка не отдаёт сертификат архива (`apkDigests.isEmpty()`).",
        })

    dl_svc = read_clean(data_dir / "DownloadForegroundService.kt")
    if dl_svc and ("PARTIAL_WAKE_LOCK" not in dl_svc or "WifiLock" not in dl_svc):
        findings.append({
            "severity": "WARN",
            "title": "Нет WakeLock/WifiLock в DownloadForegroundService.kt",
            "detail": "Фоновые загрузки могут обрываться при выключении экрана.",
        })

    vpn = read_clean(data_dir / "NativeVpnEngine.kt")
    if vpn:
        if "x-hwid" not in vpn.lower():
            findings.append({
                "severity": "WARN",
                "title": "Нет заголовка x-hwid в NativeVpnEngine.kt",
                "detail": "Панели VPN-подписок (Happ/Remnawave/Marzban) могут требовать HWID.",
            })
        if "stripAnsi" not in vpn:
            findings.append({
                "severity": "WARN",
                "title": "В NativeVpnEngine.kt не очищаются ANSI-коды из логов sing-box",
                "detail": "В UI могут попадать сырые последовательности вроде `[31mFATAL[0m`.",
            })

    dpi_dlg = read_clean(ui_comp / "DpiBypassSettingsDialog.kt")
    if dpi_dlg:
        m_vpn_field = re.search(r"value\s*=\s*vpnKeyInput(.*?)(?=\n\s*Row\(|\Z)", dpi_dlg, flags=re.S)
        if m_vpn_field and "OutlinedTextFieldDefaults.colors" not in m_vpn_field.group(1):
            findings.append({
                "severity": "WARN",
                "title": "Поле vpnKeyInput в DpiBypassSettingsDialog.kt без явной рамки",
                "detail": "Не заданы `OutlinedTextFieldDefaults.colors` — на тёмной теме граница поля сливается с фоном.",
            })


def check_secrets(findings: list[dict[str, str]]) -> None:
    scan_roots = [ROOT / "app" / "src", ROOT / "scripts", ROOT / ".github"]
    exts = {".kt", ".java", ".xml", ".json", ".py", ".sh", ".yml", ".yaml", ".kts"}
    for base in scan_roots:
        if not base.exists():
            continue
        for path in base.rglob("*"):
            if not path.is_file() or path.name == "bug_watch.py":
                continue
            if path.suffix.lower() not in exts and not path.name.startswith(".env"):
                continue
            rel = path.relative_to(ROOT).as_posix()
            try:
                content = path.read_text(encoding="utf-8", errors="ignore")
            except Exception:
                continue
            for idx, line in enumerate(content.splitlines(), 1):
                for label, pattern in SECRET_PATTERNS:
                    if pattern.search(line):
                        findings.append({
                            "severity": "ERROR",
                            "title": f"Возможная утечка секрета ({label}): {rel}:{idx}",
                            "detail": "Вынеси значение в GitHub Secrets / .env и перевыпусти токен.",
                        })
                        break


def check_invidious_health(findings: list[dict[str, str]]) -> list[str]:
    notes: list[str] = []
    inv_path = ROOT / "app" / "src" / "main" / "java" / "com" / "nothingtube" / "app" / "data" / "InvidiousFallback.kt"
    default_hosts: list[str] = []
    if inv_path.exists():
        text = inv_path.read_text(encoding="utf-8", errors="replace")
        m = re.search(r"defaultInstances\s*=\s*listOf\s*\(([^)]+)\)", text, flags=re.S)
        if m:
            default_hosts = re.findall(r'"(https://[^"]+)"', m.group(1))

    dead, alive = [], []
    for base in default_hosts:
        code, body = http_request(f"{base.rstrip('/')}/api/v1/stats", timeout=10)
        if 200 <= code < 300 and body.lstrip().startswith("{"):
            alive.append(base)
        else:
            dead.append(f"{base} (HTTP {code or 'timeout'})")

    suggestions: list[str] = []
    api_code, api_body = http_request("https://api.invidious.io/instances.json?sort_by=health", timeout=12)
    if 200 <= api_code < 300 and api_body.lstrip().startswith("["):
        try:
            for entry in json.loads(api_body):
                if not isinstance(entry, list) or len(entry) < 2 or not isinstance(entry[1], dict):
                    continue
                meta = entry[1]
                if meta.get("type") != "https" or not meta.get("api"):
                    continue
                uri = str(meta.get("uri", "")).strip().rstrip("/")
                if uri.startswith("https://") and ".onion" not in uri and ".i2p" not in uri and uri not in default_hosts:
                    suggestions.append(uri)
                if len(suggestions) >= 3:
                    break
        except Exception:
            pass

    if default_hosts:
        notes.append(f"Invidious defaultInstances: живых {len(alive)}/{len(default_hosts)}")
        if len(dead) >= 2:
            extra = f" Кандидаты из api.invidious.io: {', '.join(suggestions)}" if suggestions else ""
            title = (
                "Ни один резервный Invidious-инстанс не ответил с GitHub Runner"
                if len(alive) == 0
                else f"Недоступны {len(dead)} из {len(default_hosts)} Invidious-инстансов"
            )
            findings.append({"severity": "WARN", "title": title, "detail": ", ".join(dead) + "." + extra})
    return notes


FIREBASE_BUGS_URL = "https://nothingtube-sync-default-rtdb.europe-west1.firebasedatabase.app/rooms/NT_BUGS.json"


def check_firebase_user_reports(findings: list[dict[str, str]]) -> list[str]:
    """Fetch recent user/crash reports from Firebase NT_BUGS and deduplicate against GitHub Issues."""
    notes: list[str] = []
    code, body = http_request(FIREBASE_BUGS_URL, timeout=15)
    if not (200 <= code < 300) or not body.strip().startswith("{"):
        return notes
    try:
        raw_map = json.loads(body)
        if not isinstance(raw_map, dict) or not raw_map:
            return notes
    except Exception:
        return notes

    now_ms = int(time.time() * 1000)
    cutoff_ms = now_ms - 48 * 3600 * 1000
    recent: list[dict[str, Any]] = []
    for k, v in raw_map.items():
        if not isinstance(v, dict):
            continue
        ts = int(v.get("ts") or 0)
        if ts >= cutoff_ms:
            item = dict(v)
            item.setdefault("id", str(k))
            recent.append(item)

    notes.append(f"Отчёты пользователей (48ч): {len(recent)}")
    if not recent:
        return notes

    # Collect already reported IDs from existing bug-watch issues (open + closed)
    known_ids: set[str] = set()
    if REPO and GH_TOKEN:
        q = urllib.parse.quote(BOT_LABEL)
        ic, issues = gh_api(f"/issues?state=all&labels={q}&per_page=100")
        if ic == 200 and isinstance(issues, list):
            for iss in issues:
                blob = f"{iss.get('title', '')}\n{iss.get('body', '')}"
                for m in re.findall(r"\b(?:bg|cr|ur|dpi|err|sup)_\d+_\d+\b|\b(?:bg|cr|ur|dpi|err|sup)_\d+\b", blob):
                    known_ids.add(m)

    recent.sort(key=lambda x: int(x.get("ts") or 0), reverse=True)
    fresh = [r for r in recent if str(r.get("id", "")) not in known_ids][:10]
    for r in fresh:
        rid = redact(str(r.get("id", "")))
        lvl = str(r.get("level", "REPORT")).upper()
        tag = redact(str(r.get("tag", "App")))
        msg = redact(str(r.get("message", "")))[:240]
        dev = redact(str(r.get("device", "")))[:180]
        stack = redact(str(r.get("stack", "")))[:900]
        crumbs = r.get("crumbs") or []
        crumb_txt = "\n".join(redact(str(c))[:140] for c in crumbs[-6:]) if isinstance(crumbs, list) else ""
        detail_parts = [f"ID: `{rid}`", f"Устройство: `{dev}`", f"Сообщение: {msg}"]
        if crumb_txt:
            detail_parts.append(f"Действия:\n```\n{crumb_txt}\n```")
        if stack:
            detail_parts.append(f"Детали/лог:\n```\n{stack}\n```")
        findings.append({
            "severity": "ERROR" if lvl in {"CRASH", "USER_REPORT"} else "WARN",
            "kind": "user_report",
            "title": f"Отчёт [{lvl}/{tag}]: {msg[:72]} ({rid})",
            "detail": "\n".join(detail_parts),
        })
    return notes


def analyze_failed_workflow_run(findings: list[dict[str, str]]) -> dict[str, str]:
    info: dict[str, str] = {}
    wr = load_event().get("workflow_run") or {}
    run_id = wr.get("id")
    if not run_id:
        return info

    run_data, conclusion = wr, str(wr.get("conclusion") or "").lower()
    for _ in range(4):
        if conclusion:
            break
        time.sleep(3)
        code, fetched = gh_api(f"/actions/runs/{run_id}")
        if code == 200 and isinstance(fetched, dict):
            run_data = fetched
            conclusion = str(fetched.get("conclusion") or "").lower()

    wf_name = str(run_data.get("name") or "workflow")
    html_url = str(run_data.get("html_url") or "")
    head_branch = str(run_data.get("head_branch") or "")
    head_sha = str(run_data.get("head_sha") or "")[:7]
    info["watched_run"] = f"{wf_name} ({head_branch} @ {head_sha}): {conclusion or 'unknown'}"

    if conclusion not in {"failure", "timed_out", "startup_failure"}:
        return info

    code, jobs_data = gh_api(f"/actions/runs/{run_id}/jobs?per_page=50")
    failed_summaries: list[str] = []
    if code == 200 and isinstance(jobs_data, dict):
        for job in jobs_data.get("jobs", []):
            if str(job.get("conclusion") or "").lower() not in {"failure", "timed_out"}:
                continue
            jname = str(job.get("name") or "job")
            steps = [
                str(s.get("name"))
                for s in job.get("steps", [])
                if str(s.get("conclusion") or "").lower() in {"failure", "timed_out"}
            ]
            err_lines = gh_extract_job_errors(int(job["id"]))
            snippet = "\n".join(err_lines) if err_lines else "(не удалось извлечь строки ошибки — открой run по ссылке)"
            failed_summaries.append(f"Job: {jname}\nStep: {', '.join(steps) or 'неизвестный шаг'}\n```\n{snippet}\n```")

    detail = f"Сборка: {html_url}\nВетка/тег: `{head_branch}` (`{head_sha}`)\n\n" + (
        "\n\n".join(failed_summaries) if failed_summaries else "Подробности доступны по ссылке на запуск."
    )
    findings.append({
        "severity": "ERROR",
        "title": f"Упал workflow «{wf_name}» ({head_branch} @ {head_sha})",
        "detail": detail,
    })
    return info


def upsert_github_issue(title: str, body: str) -> tuple[str, bool]:
    if not REPO or not GH_TOKEN:
        return "", False
    gh_api(
        "/labels",
        method="POST",
        body={"name": BOT_LABEL, "color": "D71921", "description": "Автоматические находки Bug-Watch бота"},
    )
    q = urllib.parse.quote(BOT_LABEL)
    code, issues = gh_api(f"/issues?state=open&labels={q}&per_page=100")
    if code == 200 and isinstance(issues, list):
        for issue in issues:
            if str(issue.get("title", "")).strip() == title.strip():
                gh_api(f"/issues/{issue['number']}/comments", method="POST", body={"body": body})
                return str(issue.get("html_url", "")), False
    code, created = gh_api(
        "/issues",
        method="POST",
        body={"title": title[:240], "body": body[:60000], "labels": [BOT_LABEL]},
    )
    if code in (200, 201) and isinstance(created, dict):
        return str(created.get("html_url", "")), True
    return "", False


def send_telegram(text: str) -> bool:
    if not TG_TOKEN or not TG_CHAT_ID:
        return False
    chunks: list[str] = []
    cur = ""
    for line in text.splitlines(keepends=True):
        if len(cur) + len(line) > 3800:
            if cur:
                chunks.append(cur)
            cur = line[:3800]
        else:
            cur += line
    if cur:
        chunks.append(cur)
    url = f"https://api.telegram.org/bot{TG_TOKEN}/sendMessage"
    all_ok = True
    for ch in chunks:
        code, resp_text = http_request(
            url,
            method="POST",
            json_body={"chat_id": TG_CHAT_ID, "text": ch, "disable_web_page_preview": True},
            timeout=15,
        )
        if not (200 <= code < 300):
            print(f"Telegram API error HTTP {code}: {redact(resp_text)[:200]}")
            all_ok = False
    return all_ok


def main() -> int:
    findings: list[dict[str, str]] = []
    meta_notes: list[str] = []
    extra_info: dict[str, str] = {}

    if EVENT_NAME == "workflow_run":
        extra_info.update(analyze_failed_workflow_run(findings))
    else:
        ver_info = check_gradle_and_changelog(findings)
        if ver_info:
            meta_notes.append(f"Версия: {ver_info['versionName']} (code {ver_info['versionCode']})")
        check_json_and_yaml(findings)
        check_nothingtube_regressions(findings)
        check_secrets(findings)
        if CHECK_NETWORK == "true" or (CHECK_NETWORK == "auto" and EVENT_NAME in {"schedule", "workflow_dispatch"}):
            meta_notes.extend(check_invidious_health(findings))
            meta_notes.extend(check_firebase_user_reports(findings))

    errors = [f for f in findings if f["severity"] == "ERROR"]
    warns = [f for f in findings if f["severity"] == "WARN"]
    run_url = f"{SERVER_URL}/{REPO}/actions/runs/{RUN_ID}" if REPO and RUN_ID else ""

    lines = [f"## Bug-Watch Bot — `{EVENT_NAME}`"]
    if meta_notes:
        lines.append(" • ".join(meta_notes))
    if extra_info.get("watched_run"):
        lines.append(f"Отслеживаемый запуск: **{extra_info['watched_run']}**")
    if not findings:
        lines.append("Проблем не обнаружено.")
    else:
        lines.append(f"Найдено: **{len(errors)} ERROR**, **{len(warns)} WARN**")
        lines.append("")
        for f in findings:
            lines.append(f"### [{f['severity']}] {f['title']}")
            lines.append(f["detail"])
            lines.append("")
    if run_url:
        lines.append(f"[Открыть лог Bug-Watch]({run_url})")

    report_md = "\n".join(lines)
    summary_file = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary_file:
        try:
            with open(summary_file, "a", encoding="utf-8") as sf:
                sf.write(report_md + "\n")
        except Exception:
            pass
    print(report_md)

    should_alert = bool(findings) or TEST_NOTIFY
    issue_url = ""
    issue_created = False
    if should_alert and (errors or EVENT_NAME in {"schedule", "workflow_run"} or TEST_NOTIFY):
        if findings:
            top = findings[0]["title"]
            issue_title = f"[Bug-Watch] {top}" if len(findings) == 1 else f"[Bug-Watch] {top} (+{len(findings) - 1})"
        else:
            issue_title = "[Bug-Watch] Тестовая проверка бота"
        if REPO and GH_TOKEN:
            issue_url, issue_created = upsert_github_issue(issue_title, report_md)

    has_user_reports = any(f.get("kind") == "user_report" for f in findings)
    should_send_tg = TEST_NOTIFY or (
        should_alert and (EVENT_NAME != "schedule" or has_user_reports or bool(errors) or issue_created)
    )
    if should_send_tg:
        if not TG_TOKEN or not TG_CHAT_ID:
            print("Telegram alert skipped: не заданы секреты TELEGRAM_BOT_TOKEN/TG_BOT_TOKEN или TELEGRAM_CHAT_ID/TG_CHAT_ID")
        else:
            tg_lines = [
                f"NothingTube Bug-Watch ({EVENT_NAME})",
                f"Ref: {REF_NAME or 'main'} ({SHA[:7] or 'local'})",
            ]
            if meta_notes:
                tg_lines.append(" | ".join(meta_notes))
            if findings:
                tg_lines.append(f"Ошибок: {len(errors)} | Предупреждений: {len(warns)}")
                for f in findings[:10]:
                    tg_lines.append(f"\n[{f['severity']}] {f['title']}\n{f['detail'][:1200]}")
            else:
                tg_lines.append("Тест пройден: проблем не найдено.")
            if issue_url:
                tg_lines.append(f"\nIssue: {issue_url}")
            if run_url:
                tg_lines.append(f"Run: {run_url}")
            print(f"Telegram alert sent: {send_telegram(chr(10).join(tg_lines))}")

    return 1 if (errors and EVENT_NAME in {"push", "pull_request"}) else 0


if __name__ == "__main__":
    sys.exit(main())

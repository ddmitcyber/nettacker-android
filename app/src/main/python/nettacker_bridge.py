"""Nettacker bridge for the Android app.

Called from Kotlin through Chaquopy. It:
  * configures Nettacker's paths to the app's private storage,
  * runs OWASP Nettacker in *thread mode* (never multiprocessing),
  * streams log lines back to Kotlin through a callback,
  * writes the JSON report to the path given by Kotlin.

All exceptions are caught and returned as {"ok": False, "error": ...} so a
failed scan can never crash the Android app.
"""

import io
import json
import os
import re
import sys
import textwrap
import threading
import time
import traceback

_ANSI_RE = None


def _strip_ansi(text):
    global _ANSI_RE
    if _ANSI_RE is None:
        import re
        _ANSI_RE = re.compile(r"\x1b\[[0-9;]*[A-Za-z]")
    return _ANSI_RE.sub("", text)


class _LineBuffer(io.TextIOBase):
    """File-like object that splits writes into lines and forwards them."""

    def __init__(self, emit):
        self._emit = emit
        self._buf = ""
        self._lock = threading.Lock()

    def write(self, s):
        if not s:
            return 0
        with self._lock:
            self._buf += s
            while "\n" in self._buf:
                line, self._buf = self._buf.split("\n", 1)
                line = _strip_ansi(line).rstrip("\r")
                if line.strip():
                    try:
                        self._emit(line)
                    except Exception:
                        pass
        return len(s)

    def flush(self):
        with self._lock:
            if self._buf.strip():
                line = _strip_ansi(self._buf).rstrip("\r\n")
                self._buf = ""
                try:
                    self._emit(line)
                except Exception:
                    pass

    def isatty(self):
        return False

    def writable(self):
        return True


_state = {"configured": False, "home": None}
_lock = threading.Lock()
_cancel_event = threading.Event()


def configure(home_dir, extract_root=None):
    """Configure Nettacker paths and settings for Android.

    Must be called once before scan(). Safe to call again.
    """
    from pathlib import Path

    home = Path(home_dir)
    data = home / ".nettacker" / "data"
    (data / "results").mkdir(parents=True, exist_ok=True)
    (data / "tmp").mkdir(parents=True, exist_ok=True)

    # On Android the process working directory is "/" (not writable).
    # Nettacker computes CWD = Path.cwd() at import time, so chdir *before*
    # importing nettacker.config makes every default path land in app storage.
    try:
        os.chdir(str(home))
    except OSError:
        pass

    import nettacker.config as nconfig
    from nettacker.config import Config, DbConfig, DefaultSettings, PathConfig

    # Data package lives inside the extracted Python package directory.
    pkg = Path(nconfig.__file__).parent

    PathConfig.home_dir = home
    PathConfig.data_dir = data
    PathConfig.new_database_file = data / "nettacker.db"
    PathConfig.old_database_file = home / ".data" / "nettacker.db"
    PathConfig.results_dir = data / "results"
    PathConfig.tmp_dir = data / "tmp"

    # If Chaquopy extracted the package data to filesystem, these already
    # point to real files. Keep them relative to the package as Nettacker does.
    PathConfig.modules_dir = pkg / "modules"
    PathConfig.locale_dir = pkg / "locale"
    PathConfig.payloads_dir = pkg / "lib" / "payloads"
    PathConfig.web_static_dir = pkg / "web" / "static"
    PathConfig.logo_file = pkg / "logo.txt"
    PathConfig.graph_dir = pkg / "lib" / "graph"
    PathConfig.module_protocols_dir = pkg / "core" / "lib"
    PathConfig.user_agents_file = pkg / "lib" / "payloads" / "User-Agents" / "web_browsers_user_agents.txt"

    # Nettacker reads db settings through Config.db.as_dict(), which is a
    # classmethod that returns *class* attributes (DbConfig.name, ...).
    # Setting only Config.db.name (instance attribute) is ignored by
    # db_inputs()/sqlite_create_tables(), so SQLAlchemy kept using the
    # unwritable CWD default -> "sqlite3.OperationalError: unable to open
    # database file". Set BOTH class and instance attributes.
    db_file = str(PathConfig.new_database_file)
    DbConfig.engine = "sqlite"
    DbConfig.name = db_file
    Config.db.engine = "sqlite"
    Config.db.name = db_file

    # apsw is not available on Android -> use SQLAlchemy's sqlite driver.
    DefaultSettings.use_apsw_for_sqlite = False
    Config.settings.use_apsw_for_sqlite = False
    # Defaults that make scanning on a phone gentle.
    DefaultSettings.thread_per_host = 10
    DefaultSettings.parallel_module_scan = 1
    Config.settings.thread_per_host = 10
    Config.settings.parallel_module_scan = 1

    # Make sure a default report path exists in the app dir.
    report_default = str(data / "results" / "results_default.html")
    DefaultSettings.report_path_filename = report_default
    Config.settings.report_path_filename = report_default

    _state["configured"] = True
    _state["home"] = home
    return {
        "ok": True,
        "home": str(home),
        "modules_dir": str(PathConfig.modules_dir),
        "modules_dir_exists": PathConfig.modules_dir.is_dir(),
        "locale_dir_exists": PathConfig.locale_dir.is_dir(),
    }


def version():
    try:
        from nettacker import version as v
        return {"ok": True, "version": v.__version__, "release": v.__release_name__}
    except Exception as e:
        return {"ok": False, "error": f"{type(e).__name__}: {e}"}


def module_count():
    """Count module YAML files visible to Nettacker on this device."""
    try:
        from nettacker.config import PathConfig
        files = sorted(PathConfig.modules_dir.glob("**/*.yaml"))
        return {"ok": True, "count": len(files)}
    except Exception as e:
        return {"ok": False, "error": f"{type(e).__name__}: {e}", "count": 0}


def list_modules():
    """Return the real module list + profiles loaded by Nettacker itself."""
    try:
        from nettacker.core.arg_parser import ArgParser
        mods = ArgParser.load_modules(full_details=True)
        profiles = ArgParser.load_profiles()
        out = []
        for name in sorted(mods.keys()):
            if name in ("all", "..."):
                continue
            info = mods[name] or {}
            out.append({
                "name": name,
                "severity": str(info.get("severity", "")),
                "description": (info.get("description") or "").strip(),
                "profiles": list(info.get("profiles", [])),
            })
        prof_out = {}
        for p, ms in profiles.items():
            if p == "all":
                continue
            prof_out[p] = list(ms)
        return {"ok": True, "modules": out, "profiles": prof_out}
    except Exception as e:
        return {"ok": False, "error": f"{type(e).__name__}: {e}"}


def cancel():
    """Ask the running scan to stop (cooperative: Nettacker threads finish)."""
    _cancel_event.set()
    return {"ok": True}


def _run_thread_mode(app, scan_id, emit):
    """Run Nettacker's scan in threads instead of multiprocessing.Process.

    Mirrors Nettacker.run() (expand targets -> start_scan -> create_report)
    but calls scan_target_group() on threads, because Android lacks
    multiprocessing's sem_open support.
    """
    from nettacker.core.graph import create_report
    from nettacker.core.utils import common as common_utils

    app.arguments.targets = app.expand_targets(scan_id)
    if not app.arguments.targets:
        emit("no any live service found to scan.")
        return True

    target_groups = common_utils.generate_target_groups(
        app.arguments.targets, app.arguments.set_hardware_usage
    )
    for target_group in target_groups:
        for target in target_group:
            for module_name in app.arguments.selected_modules:
                from nettacker.database.db import remove_old_logs
                remove_old_logs({
                    "target": target,
                    "module_name": module_name,
                    "scan_id": scan_id,
                    "scan_compare_id": app.arguments.scan_compare_id,
                })
    for _ in range(target_groups.count([])):
        target_groups.remove([])

    emit("imported %d targets in %d process(es)." % (len(app.arguments.targets), len(target_groups)))
    threads = []
    for t_id, tg in enumerate(target_groups):
        if _cancel_event.is_set():
            break
        t = threading.Thread(target=app.scan_target_group, args=(tg, scan_id, t_id),
                             name=f"nettacker-group-{t_id}", daemon=True)
        t.start()
        threads.append(t)
    for t in threads:
        while t.is_alive():
            if _cancel_event.is_set():
                emit("cancellation requested; waiting for worker threads to finish...")
                break
            t.join(0.2)
        if _cancel_event.is_set():
            break

    create_report(app.arguments, scan_id)
    return True


_LOG_LINE_RE = re.compile(r"^\[\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}\]\[")
_WARN_LINE_RE = re.compile(r"^.*:\d+: [A-Za-z_]*Warning: ")


def _is_warning_line(s):
    if "ResourceWarning" in s:
        return True
    if _WARN_LINE_RE.match(s):
        return True
    if s.startswith("Exception ignored in:"):
        return True
    if "warnings.warn(" in s:
        return True
    return False


def _is_table_line(s):
    if s.startswith("+") and s.endswith("+") and all(c in "+-= " for c in s):
        return True
    if s.startswith("|") and s.endswith("|"):
        return True
    if s.startswith("Software Details: OWASP Nettacker version"):
        return True
    return False


def _collect_logs(obj, out):
    if isinstance(obj, dict):
        for key, value in obj.items():
            if key == "log" and value:
                if isinstance(value, str):
                    out.append(value)
                else:
                    out.append(json.dumps(value, ensure_ascii=False, sort_keys=True))
            else:
                _collect_logs(value, out)
    elif isinstance(obj, list):
        for item in obj:
            _collect_logs(item, out)


def _shorten(text, limit=500):
    text = re.sub(r"\s+", " ", str(text)).strip()
    if len(text) <= limit:
        return text
    return text[: limit - 3] + "..."


def _event_summary_lines(events, max_log_chars=500, wrap_width=100):
    """Ringkasan pendek per event: modul, port, dan logs yang dibungkus rapi."""
    lines = []
    if not events:
        lines.append("0 event (tidak ada temuan).")
        return lines
    for idx, ev in enumerate(events, 1):
        if not isinstance(ev, dict):
            continue
        module = str(ev.get("module_name") or "?")
        port = ev.get("port")
        port_s = "-" if port in (None, "") else str(port)
        target = str(ev.get("target") or "?")
        lines.append(f"{idx}. modul={module} port={port_s} target={target}")
        j = ev.get("json_event")
        if isinstance(j, str):
            try:
                j = json.loads(j)
            except Exception:
                j = None
        logs = []
        _collect_logs(j if j is not None else ev, logs)
        seen = set()
        uniq = []
        for item in logs:
            short = _shorten(item, max_log_chars)
            if short and short not in seen:
                seen.add(short)
                uniq.append(short)
        if not uniq:
            lines.append("   log: Detected")
        else:
            for item in uniq:
                wrapped = textwrap.wrap(item, width=wrap_width) or [""]
                lines.append("   log: " + wrapped[0])
                for cont in wrapped[1:]:
                    lines.append("        " + cont)
    return lines


def summarize_report(out_path, max_chars=4000):
    """Ringkasan event (bukan JSON/log mentah) untuk dikirim ke AI."""
    try:
        if not os.path.exists(out_path):
            return {"ok": True, "text": "0 event (tidak ada temuan).", "events": 0, "truncated": False}
        with open(out_path, "r", encoding="utf-8", errors="replace") as f:
            data = json.load(f)
        if not isinstance(data, list):
            data = []
        text = "\n".join(_event_summary_lines(data))
        truncated = len(text) > max_chars
        if truncated:
            text = text[:max_chars].rsplit("\n", 1)[0] + "\n... (ringkasan dipotong)"
        return {"ok": True, "text": text, "events": len(data), "truncated": truncated}
    except Exception as e:
        return {"ok": False, "error": f"{type(e).__name__}: {e}", "text": "", "events": 0, "truncated": False}


def scan(argv, out_path, emit=None):
    """Run a validated Nettacker command in thread mode.

    argv: list of args WITHOUT the leading "nettacker" program name and
          WITHOUT -o (Kotlin appends out_path itself).
    out_path: path of the JSON report to write.
    emit: Python callable(str) called for each log line.
    """
    if emit is None:
        def emit(_line):
            pass

    _cancel_event.clear()
    result = {"ok": False, "out_path": out_path, "events": 0, "error": None, "log": []}
    log_tail = []
    banner_done = [False]
    prev_warning = [False]

    def _emit(line):
        s = line.strip()
        if not s:
            return
        # Buang banner ASCII di awal output (sebelum baris log Nettacker pertama).
        if not banner_done[0]:
            if _LOG_LINE_RE.match(s) or s.startswith(
                ("ScanID:", "[error]", "[trace]", "no any live service")
            ):
                banner_done[0] = True
            else:
                return
        # Buang peringatan Python (ResourceWarning dkk.) beserta baris lanjutannya.
        if prev_warning[0]:
            if line[:1].isspace():
                return
            prev_warning[0] = False
        if _is_warning_line(s):
            prev_warning[0] = True
            return
        # Buang tabel texttable mentah; diganti ringkasan event di bawah.
        if _is_table_line(s):
            return
        if len(log_tail) < 2000:
            log_tail.append(line)
        try:
            emit(line)
        except Exception:
            pass

    if not _state["configured"]:
        result["error"] = "bridge not configured"
        return result

    old_argv = sys.argv
    old_stdout, old_stderr = sys.stdout, sys.stderr
    buf_out = _LineBuffer(_emit)
    buf_err = _LineBuffer(_emit)

    try:
        # Nettacker's argparse uses sys.argv; make sure logger's cached
        # properties (run_from_api, verbose_mode_is_enabled) read our argv.
        sys.argv = ["nettacker"] + list(argv) + ["-o", out_path]
        sys.stdout = buf_out
        sys.stderr = buf_err

        from nettacker import logger as nlogger
        lg = nlogger.get_logger()
        for attr in ("run_from_api", "verbose_mode_is_enabled", "event_verbose_mode_is_enabled"):
            try:
                lg.__dict__.pop(attr, None)
            except Exception:
                pass

        from nettacker.config import Config
        from nettacker.core.app import Nettacker
        from nettacker.core.utils.common import generate_random_token

        # Remove any pre-existing output file so we never read a stale report.
        try:
            if os.path.exists(out_path):
                os.remove(out_path)
        except Exception:
            pass

        app = Nettacker()
        scan_id = generate_random_token(32)
        _emit("ScanID: %s" % scan_id)
        _run_thread_mode(app, scan_id, _emit)

        # Flush buffered output.
        buf_out.flush()
        buf_err.flush()

        events = 0
        if os.path.exists(out_path):
            try:
                with open(out_path, "r", encoding="utf-8", errors="replace") as f:
                    data = json.load(f)
                if isinstance(data, list):
                    events = len(data)
                    prev_warning[0] = False
                    _emit("[hasil] Ringkasan event:")
                    for summary_line in _event_summary_lines(data):
                        _emit("  " + summary_line)
                else:
                    events = 0
            except Exception:
                events = 0

        result["ok"] = True
        result["events"] = events
        result["scan_id"] = scan_id
        result["log"] = log_tail[-500:]
        _emit("ScanID: %s done!" % scan_id)
        return result

    except SystemExit as e:
        # die_failure() / die_success() call sys.exit()
        code = getattr(e, "code", None)
        buf_out.flush(); buf_err.flush()
        msg = "Nettacker exited with code %s" % code
        result["error"] = msg
        result["log"] = log_tail[-500:]
        _emit("[error] " + msg)
        return result
    except Exception as e:
        buf_out.flush(); buf_err.flush()
        tb = traceback.format_exc()
        result["error"] = "%s: %s" % (type(e).__name__, e)
        result["log"] = log_tail[-500:]
        _emit("[error] " + result["error"])
        for ln in tb.splitlines()[-8:]:
            _emit("[trace] " + ln)
        return result
    finally:
        sys.argv = old_argv
        sys.stdout = old_stdout
        sys.stderr = old_stderr


def read_report(out_path, max_chars=8000):
    """Read the JSON report, return trimmed string for the AI."""
    try:
        if not os.path.exists(out_path):
            return {"ok": True, "text": "[]", "events": 0, "truncated": False}
        with open(out_path, "r", encoding="utf-8", errors="replace") as f:
            raw = f.read()
        events = 0
        try:
            data = json.loads(raw)
            events = len(data) if isinstance(data, list) else 0
        except Exception:
            pass
        truncated = len(raw) > max_chars
        return {"ok": True, "text": raw[:max_chars], "events": events,
                "truncated": truncated, "length": len(raw)}
    except Exception as e:
        return {"ok": False, "error": f"{type(e).__name__}: {e}", "text": "", "events": 0}


def self_test(target="127.0.0.1", out_path=None):
    """Small helper used during development/tests: run port_scan on a port."""
    return scan(["-i", target, "-m", "port_scan", "-g", "8080", "-t", "5", "-T", "2"], out_path)

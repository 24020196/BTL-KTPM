"""Bộ chạy so sánh dùng chung cho các thí nghiệm Phase 2 (E2-E6).

Mỗi lượt đo: nạp lại dữ liệu và xóa Redis -> khởi động đúng biến thể -> warm-up
-> chạy k6 và ghi CPU/RAM -> tắt ứng dụng. Các biến thể chạy xen kẽ
(A, B, A, B, ...) để nhiễu của máy chia đều, sau đó lấy trung vị.

Chạy trên Kaggle CPU (Linux, quyền root). Chỉ dùng thư viện chuẩn của Python.
"""
import json
import os
import platform
import secrets
import shutil
import statistics
import subprocess
import tarfile
import tempfile
import threading
import time
import urllib.error
import urllib.request

BASE_URL = "http://127.0.0.1:8080"
KEY_DIR = "/tmp/byteme-keys"
DB_PASSWORD = "local-development-only"  # chỉ dùng cho MySQL tạm trong máy đo
K6_VERSION = "v2.4.0"
BACKEND_HEAP = ["-Xms2g", "-Xmx6g"]
GATEKEEPER_HEAP = ["-Xms512m", "-Xmx1g"]

# Mỗi biến thể: file jar, schema, có Gatekeeper phía trước hay không, và biến môi trường riêng.
PHASE1 = {
    "name": "phase1",
    "jar": "app-phase1.jar",
    "schema": "schema-phase1.sql",
    "gatekeeper": False,
    "redis": False,
    "env": {},
}

PHASE2 = {
    "name": "phase2",
    "jar": "app-phase2.jar",
    "schema": "schema-phase2.sql",
    "gatekeeper": True,
    "redis": True,
    "env": {
        "BYTEME_CACHE_ENABLED": "true",
        "BYTEME_RATE_LIMIT_REDIS_ENABLED": "true",
        "BYTEME_BULKHEAD_LANES_ENABLED": "true",
        "BYTEME_BULKHEAD_DUAL_POOL_ENABLED": "true",
    },
    "gatekeeper_env": {
        "GATEKEEPER_JWT_ENABLED": "true",
        "GATEKEEPER_RATE_LIMIT_ENABLED": "true",
        "GATEKEEPER_RATE_LIMIT_REDIS_ENABLED": "true",
        "GATEKEEPER_BULKHEAD_ENABLED": "true",
    },
}


def variant(base, name, env=None, gatekeeper_env=None, **changes):
    """Tạo biến thể mới từ một biến thể có sẵn, ví dụ tắt cache:
    variant(PHASE2, "cache-off", env={"BYTEME_CACHE_ENABLED": "false"})."""
    result = dict(base, name=name, **changes)
    result["env"] = dict(base.get("env", {}), **(env or {}))
    result["gatekeeper_env"] = dict(base.get("gatekeeper_env", {}), **(gatekeeper_env or {}))
    return result


PROFILES = {
    # smoke: chỉ để kiểm tra công cụ chạy được, số đo không dùng để kết luận.
    "smoke": {"warmup": "15s", "stages": ["15s:20", "30s:50", "5s:0"]},
    # full: giữ nguyên các bậc tải khai báo trong kịch bản.
    "full": {"warmup": "60s", "stages": []},
}


def sh(cmd, check=True, input_text=None, timeout=900):
    proc = subprocess.run(cmd, input=input_text, text=True, capture_output=True, timeout=timeout)
    if check and proc.returncode != 0:
        tail = (proc.stderr or proc.stdout or "").strip()[-1500:]
        raise RuntimeError(f"Lệnh thất bại (exit={proc.returncode}): {cmd}\n{tail}")
    return proc


# ---------------------------------------------------------------- chuẩn bị máy

def setup_machine():
    """Cài Java 21, MySQL, Redis, k6 và sinh cặp khóa RSA dùng tạm."""
    os.environ["DEBIAN_FRONTEND"] = "noninteractive"
    sh(["apt-get", "update", "-qq"])
    sh(["apt-get", "install", "-y", "-qq", "openjdk-21-jdk", "mysql-server", "redis-server", "openssl"])
    if shutil.which("k6") is None:
        name = f"k6-{K6_VERSION}-linux-amd64"
        url = f"https://github.com/grafana/k6/releases/download/{K6_VERSION}/{name}.tar.gz"
        with tempfile.TemporaryDirectory() as tmp:
            archive = os.path.join(tmp, "k6.tar.gz")
            urllib.request.urlretrieve(url, archive)
            with tarfile.open(archive) as tar:
                tar.extractall(tmp)
            shutil.copy2(os.path.join(tmp, name, "k6"), "/usr/local/bin/k6")
        os.chmod("/usr/local/bin/k6", 0o755)
    sh(["service", "mysql", "start"])
    sh(["redis-server", "--daemonize", "yes", "--bind", "127.0.0.1", "--port", "6379"])

    os.makedirs(KEY_DIR, exist_ok=True)
    private, public = f"{KEY_DIR}/private.pem", f"{KEY_DIR}/public.pem"
    sh(["openssl", "genpkey", "-algorithm", "RSA", "-out", private, "-pkeyopt", "rsa_keygen_bits:2048"])
    sh(["openssl", "rsa", "-pubout", "-in", private, "-out", public])
    os.chmod(private, 0o600)


def copy_to_local_disk(dataset_dir, target="/tmp/byteme-data"):
    """Chép dataset sang ổ đĩa của máy. Chạy jar thẳng từ /kaggle/input làm ứng dụng
    khởi động mất nhiều phút."""
    shutil.copytree(dataset_dir, target, dirs_exist_ok=True)
    return target


def environment_info(dataset_dir):
    def first_line(cmd):
        proc = sh(cmd, check=False)
        text = (proc.stdout or proc.stderr or "").strip()
        return text.splitlines()[0] if text else "?"

    memory_mb = None
    if os.path.exists("/proc/meminfo"):
        memory_mb = read_meminfo()["MemTotal"] // 1024
    info = {
        "cpus": os.cpu_count(),
        "memory_mb": memory_mb,
        "os": platform.platform(),
        "java": first_line(["java", "-version"]),
        "mysql": first_line(["mysql", "--version"]),
        "redis": first_line(["redis-server", "--version"]),
        "k6": first_line(["k6", "version"]),
        "backend_heap": " ".join(BACKEND_HEAP),
        "gatekeeper_heap": " ".join(GATEKEEPER_HEAP),
    }
    build_info = os.path.join(dataset_dir, "build-info.json")
    if os.path.exists(build_info):
        with open(build_info, encoding="utf-8-sig") as fh:
            info["build"] = json.load(fh)
    return info


# ---------------------------------------------------------------- một lượt đo

def reset_data(dataset_dir, schema_file):
    sh(["mysql", "-u", "root"], input_text=(
        "DROP DATABASE IF EXISTS starter;\n"
        "CREATE DATABASE starter CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;\n"
        f"CREATE USER IF NOT EXISTS 'starter'@'localhost' IDENTIFIED BY '{DB_PASSWORD}';\n"
        f"CREATE USER IF NOT EXISTS 'starter'@'127.0.0.1' IDENTIFIED BY '{DB_PASSWORD}';\n"
        "GRANT ALL PRIVILEGES ON starter.* TO 'starter'@'localhost';\n"
        "GRANT ALL PRIVILEGES ON starter.* TO 'starter'@'127.0.0.1';\n"
    ))
    for file_name in (schema_file, "seed.sql"):
        with open(os.path.join(dataset_dir, file_name), encoding="utf-8") as fh:
            sh(["mysql", "-u", "starter", f"-p{DB_PASSWORD}", "starter"], input_text=fh.read())
    sh(["redis-cli", "FLUSHALL"])


def start_app(dataset_dir, spec, run_dir):
    shared_secret = secrets.token_hex(32)
    env = dict(os.environ)
    env.update({
        "SERVER_PORT": "8081" if spec["gatekeeper"] else "8080",
        "DB_URL": "jdbc:mysql://127.0.0.1:3306/starter?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC",
        "DB_USERNAME": "starter",
        "DB_PASSWORD": DB_PASSWORD,
        "AUTH_JWT_PRIVATE_KEY_FILE": f"{KEY_DIR}/private.pem",
        "AUTH_JWT_PUBLIC_KEY_FILE": f"{KEY_DIR}/public.pem",
    })
    if spec["redis"]:
        env.update({"REDIS_HOST": "127.0.0.1", "REDIS_PORT": "6379"})
    if spec["gatekeeper"]:
        env.update({
            "BYTEME_GATEWAY_ENFORCE_INTERNAL_AUTH": "true",
            "BYTEME_GATEWAY_TRUST_FORWARDED_HEADERS": "true",
            "GATEWAY_SHARED_SECRET": shared_secret,
        })
    env.update(spec.get("env", {}))
    processes = [launch(BACKEND_HEAP, os.path.join(dataset_dir, spec["jar"]), env, f"{run_dir}/backend.log")]

    if spec["gatekeeper"]:
        # Gatekeeper không nhận thông tin database hay private key.
        gk_env = {k: v for k, v in os.environ.items() if not k.startswith("DB_")}
        gk_env.update({
            "SERVER_PORT": "8080",
            "BACKEND_URI": "http://127.0.0.1:8081",
            "REDIS_HOST": "127.0.0.1",
            "REDIS_PORT": "6379",
            "GATEKEEPER_PUBLIC_KEY_FILE": f"{KEY_DIR}/public.pem",
            "GATEWAY_SHARED_SECRET": shared_secret,
        })
        gk_env.update(spec.get("gatekeeper_env", {}))
        processes.append(launch(GATEKEEPER_HEAP, os.path.join(dataset_dir, "gatekeeper.jar"),
                                gk_env, f"{run_dir}/gatekeeper.log"))
    return processes


def launch(heap, jar, env, log_path):
    log = open(log_path, "w", encoding="utf-8")
    proc = subprocess.Popen(["java", *heap, "-jar", jar], env=env, stdout=log, stderr=subprocess.STDOUT)
    proc.log_path = log_path
    return proc


# Máy Kaggle khởi động Spring Boot chậm: lượt đo ngày 11/12 mất 410 giây.
def wait_until_ready(processes, timeout=900):
    started = time.time()
    while time.time() - started < timeout:
        if any(p.poll() is not None for p in processes):
            break
        try:
            with urllib.request.urlopen(f"{BASE_URL}/api/foods", timeout=3) as response:
                if response.status == 200:
                    return round(time.time() - started, 1)
        except (urllib.error.URLError, OSError):
            pass
        time.sleep(2)
    tails = []
    for proc in processes:
        with open(proc.log_path, encoding="utf-8", errors="replace") as fh:
            tails.append(f"=== {proc.log_path} ===\n" + "".join(fh.readlines()[-40:]))
    raise RuntimeError("Ứng dụng không khởi động được.\n" + "\n".join(tails))


def stop_app(processes):
    for proc in processes:
        proc.terminate()
    for proc in processes:
        try:
            proc.wait(timeout=30)
        except subprocess.TimeoutExpired:
            proc.kill()
            proc.wait()


def read_meminfo():
    with open("/proc/meminfo") as fh:
        return {line.split(":")[0]: int(line.split()[1]) for line in fh}


def read_cpu_times():
    with open("/proc/stat") as fh:
        values = [int(v) for v in fh.readline().split()[1:9]]
    return sum(values), values[3] + values[4]  # tổng, nhàn rỗi (idle + iowait)


class ResourceSampler:
    """Ghi %CPU và RAM đang dùng của cả máy mỗi giây (gồm cả k6, MySQL, Redis)."""

    def __init__(self):
        self.cpu, self.memory_mb = [], []
        self._stop = threading.Event()
        self._thread = threading.Thread(target=self._run, daemon=True)

    def _run(self):
        total, idle = read_cpu_times()
        while not self._stop.wait(1):
            new_total, new_idle = read_cpu_times()
            if new_total > total:
                self.cpu.append(100 * (1 - (new_idle - idle) / (new_total - total)))
            total, idle = new_total, new_idle
            memory = read_meminfo()
            self.memory_mb.append((memory["MemTotal"] - memory["MemAvailable"]) // 1024)

    def __enter__(self):
        self._thread.start()
        return self

    def __exit__(self, *exc):
        self._stop.set()
        self._thread.join()

    def summary(self):
        return {
            "cpu_avg_percent": round(statistics.mean(self.cpu), 1) if self.cpu else None,
            "memory_max_mb": max(self.memory_mb) if self.memory_mb else None,
        }


def run_k6(dataset_dir, script, summary_path, log_path, stages=(), k6_env=None):
    command = ["k6", "run", "--quiet"]
    for stage in stages:
        command += ["--stage", stage]
    command.append(os.path.join(dataset_dir, script))
    env = dict(os.environ, SUMMARY_PATH=summary_path, **(k6_env or {}))
    with open(log_path, "w", encoding="utf-8") as log:
        code = subprocess.run(command, env=env, stdout=log, stderr=subprocess.STDOUT, timeout=1800).returncode
    # 99 = có ngưỡng không đạt: vẫn là một lượt đo hợp lệ.
    if code not in (0, 99) or not os.path.exists(summary_path):
        with open(log_path, encoding="utf-8", errors="replace") as fh:
            raise RuntimeError(f"k6 lỗi (exit={code}):\n" + fh.read()[-2000:])
    return code


# ---------------------------------------------------------------- tổng hợp số liệu

def api_key(url):
    """'http://localhost:8080/api/foods/search?q=x' -> 'foods_search'."""
    path = url.split("8080", 1)[-1].split("?")[0]
    return path.strip("/").replace("api/", "").replace("/", "_")


def extract_metrics(summary):
    """Rút các số cần so sánh từ báo cáo JSON của k6."""
    metrics = summary["metrics"]
    seconds = summary["state"]["testRunDurationMs"] / 1000

    def value(name, key, default=0):
        return metrics.get(name, {}).get("values", {}).get(key, default)

    statuses = {}
    for name, data in metrics.items():
        if name.startswith("http_reqs{status:"):
            count = data["values"].get("count", 0)
            if count:
                statuses[name[len("http_reqs{status:"):-1]] = count
    success = sum(count for status, count in statuses.items() if status.startswith("2"))
    server_errors = sum(count for status, count in statuses.items() if status.startswith("5"))
    total = value("http_reqs", "count")

    result = {
        "requests": total,
        "rps": round(value("http_reqs", "rate"), 1),
        "goodput_rps": round(success / seconds, 1) if seconds else 0,
        "success_percent": round(100 * success / total, 2) if total else 0,
        "server_error_count": server_errors,
        "p50_ms": round(value("http_req_duration", "med"), 1),
        "p95_ms": round(value("http_req_duration", "p(95)"), 1),
        "p99_ms": round(value("http_req_duration", "p(99)"), 1),
        "count_429": statuses.get("429", 0),
        "count_503": statuses.get("503", 0),
        "statuses": statuses,
    }
    ok = "http_req_duration{expected_response:true}"
    if ok in metrics:
        result["p50_ok_ms"] = round(value(ok, "med"), 1)
        result["p95_ok_ms"] = round(value(ok, "p(95)"), 1)
        result["p99_ok_ms"] = round(value(ok, "p(99)"), 1)
    for name, data in metrics.items():
        if name.startswith("http_req_duration{name:"):
            key = name[len("http_req_duration{name:"):-1]
            result[f"p50_ms_{key}"] = round(data["values"].get("med", 0), 1)
            result[f"p95_ms_{key}"] = round(data["values"].get("p(95)", 0), 1)
            result[f"p99_ms_{key}"] = round(data["values"].get("p(99)", 0), 1)
        if name.startswith("http_req_duration{url:"):
            url, _, only_ok = name[len("http_req_duration{url:"):-1].partition(",")
            prefix = "p95_ok_ms" if only_ok else "p95_ms"
            result[f"{prefix}_{api_key(url)}"] = round(data["values"].get("p(95)", 0), 1)
        if name.startswith("http_reqs{url:"):
            url, _, status = name[len("http_reqs{url:"):-1].partition(",status:")
            result[f"count_{status}_{api_key(url)}"] = data["values"].get("count", 0)
    return result


def aggregate(runs):
    """Trung vị, nhỏ nhất, lớn nhất của từng số đo theo biến thể."""
    grouped = {}
    for run in runs:
        grouped.setdefault(run["variant"], []).append(run["metrics"])
    result = {}
    for name, items in grouped.items():
        result[name] = {}
        for key in items[0]:
            values = [item.get(key) for item in items]
            if all(isinstance(v, (int, float)) for v in values):
                result[name][key] = {
                    "median": round(statistics.median(values), 2),
                    "min": min(values),
                    "max": max(values),
                }
    return result


def markdown_table(experiment, profile, reps, summary):
    names = list(summary)
    keys = list(dict.fromkeys(key for name in names for key in summary[name]))
    lines = [
        f"# Kết quả {experiment}",
        "",
        f"Profile `{profile}`, {reps} lượt mỗi biến thể. Ô: trung vị (nhỏ nhất – lớn nhất).",
        "",
        "| Số đo | " + " | ".join(names) + " |",
        "|---|" + "---|" * len(names),
    ]
    for key in keys:
        cells = []
        for name in names:
            item = summary[name].get(key)
            cells.append(f"{item['median']} ({item['min']} – {item['max']})" if item else "-")
        lines.append(f"| `{key}` | " + " | ".join(cells) + " |")
    return "\n".join(lines) + "\n"


# ---------------------------------------------------------------- chạy thí nghiệm

def warm_up(dataset_dir, profile):
    env = dict(os.environ, WARMUP_DURATION=PROFILES[profile]["warmup"])
    subprocess.run(["k6", "run", "--quiet", os.path.join(dataset_dir, "k6-warmup.js")],
                   env=env, capture_output=True, check=True, timeout=600)

def run_experiment(experiment, variants, dataset_dir, out_dir, script="k6-phase1-run.js",
                   profile="full", reps=3, probe=None, k6_env=None, use_stages=True):
    """Chạy các biến thể xen kẽ `reps` vòng và ghi results.json, results.md vào out_dir.

    probe: đối tượng có before_load() và after_load() -> dict, để đo thêm số liệu riêng.
    use_stages: đặt False khi kịch bản tự khai báo scenarios (--stage sẽ ghi đè chúng).
    """
    os.makedirs(out_dir, exist_ok=True)
    environment = environment_info(dataset_dir)
    runs = []
    for rep in range(1, reps + 1):
        for spec in variants:
            label = f"{spec['name']}-rep{rep}"
            run_dir = os.path.join(out_dir, "runs", label)
            os.makedirs(run_dir, exist_ok=True)
            print(f"[{experiment}] {label}: nạp dữ liệu, khởi động...", flush=True)
            reset_data(dataset_dir, spec["schema"])
            processes = start_app(dataset_dir, spec, run_dir)
            try:
                startup = wait_until_ready(processes)
                print(f"[{experiment}] {label}: sẵn sàng sau {startup}s, warm-up...", flush=True)
                warm_up(dataset_dir, profile)
                print(f"[{experiment}] {label}: đang đo...", flush=True)
                summary_path = os.path.join(run_dir, "k6-summary.json")
                if probe:
                    probe.before_load()
                with ResourceSampler() as sampler:
                    exit_code = run_k6(dataset_dir, script, summary_path, os.path.join(run_dir, "k6.log"),
                                       stages=PROFILES[profile]["stages"] if use_stages else (),
                                       k6_env=k6_env)
                extra = probe.after_load() if probe else {}  # cần ứng dụng còn đang chạy
            finally:
                stop_app(processes)
            with open(summary_path, encoding="utf-8") as fh:
                metrics = extract_metrics(json.load(fh))
            metrics.update(sampler.summary())
            metrics.update(extra)
            runs.append({"variant": spec["name"], "rep": rep, "k6_exit": exit_code,
                         "startup_seconds": startup, "metrics": metrics})
            print(f"[{experiment}] {label}: rps={metrics['rps']} p95={metrics['p95_ms']}ms "
                  f"success={metrics['success_percent']}%", flush=True)
            # Ghi sau mỗi lượt để không mất dữ liệu nếu lượt sau lỗi.
            summary = aggregate(runs)
            with open(os.path.join(out_dir, "results.json"), "w", encoding="utf-8") as fh:
                json.dump({"experiment": experiment, "profile": profile, "reps": reps, "script": script,
                           "environment": environment, "variants": variants, "runs": runs,
                           "summary": summary}, fh, indent=2, ensure_ascii=False)
            with open(os.path.join(out_dir, "results.md"), "w", encoding="utf-8") as fh:
                fh.write(markdown_table(experiment, profile, reps, summary))
    return aggregate(runs)

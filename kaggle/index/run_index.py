"""Thí nghiệm index: xuất phát từ Phase 1, đề xuất, rồi nghiệm thu bằng đúng bài đo đó.

Với mỗi cỡ dữ liệu, trên cùng một database:
  1. Tạo bảng bằng schema Phase 1 (commit be5eb8a) và nạp data.sql.
  2. Đo các câu truy vấn mà app Phase 1 chạy  -> "trước".
  3. Chạy file nâng cấp thật của repo (02_p2_menu_query_indexes.sql).
  4. Đo lại y hệt các câu đó                  -> "sau", và so kết quả trả về.

Ngưỡng đặt trước khi đo (xem các hằng số bên dưới):
  - Một yêu cầu "có vấn đề" nếu ở cỡ lớn nhất, bản Phase 1 phải đọc ít nhất PROBLEM_FACTOR lần
    số dòng nó trả về. Yêu cầu không có vấn đề thì không xét ngưỡng giảm.
  - Yêu cầu có vấn đề "đạt" nếu ở cỡ JUDGE_SIZE, sau khi thêm index: số dòng phải đọc giảm ít nhất
    ROWS_CUT_PERCENT %, thời gian trung vị giảm ít nhất TIME_CUT_PERCENT %, và ở mọi cỡ kết quả
    trả về giống hệt trước.
  - Một index "đáng giữ" nếu có ít nhất một yêu cầu có vấn đề dùng nó và đạt.

Dùng:
  python run_index.py --repo <thư mục repo> --out <thư mục kết quả> [--sizes 10000,100000,1000000]
"""
import argparse
import datetime
import hashlib
import json
import os
import platform
import re
import statistics
import subprocess
import time

import pymysql
from pymysql.constants import CLIENT

PHASE1_COMMIT = "be5eb8a"
PHASE1_SCHEMA = "src/main/resources/db/schema.sql"
UPGRADE_FILE = "src/main/resources/db/upgrades/02_p2_menu_query_indexes.sql"
DATA_FILE = "kaggle/index/data.sql"
DATABASE = "byteme_index"

SIZES = (10_000, 100_000, 1_000_000)
CUSTOMERS = 2_000
ACTIVE_QUEUE = 200
CUSTOMER_ID = 7       # một khách bình thường, có số đơn bằng mức trung bình
CATEGORY_ID = 3
PAGE_SIZE = 20        # mặc định của GET /api/orders

WARMUP = 3
REPS = 15
WRITE_ROWS = 2_000    # đơn mới để đo cái giá của index khi ghi
WRITE_REPS = 5

PROBLEM_FACTOR = 100
JUDGE_SIZE = 100_000
ROWS_CUT_PERCENT = 80
TIME_CUT_PERCENT = 50

ALL_STATUSES = ("PENDING", "CONFIRMED", "PROCESSING", "SHIPPING", "COMPLETED", "CANCELLED")
EMPLOYEE_QUEUE = ("PENDING", "CONFIRMED", "PROCESSING", "SHIPPING")  # OrderService.EMPLOYEE_QUEUE
READ_COUNTERS = ("Handler_read_first", "Handler_read_key", "Handler_read_last", "Handler_read_next",
                 "Handler_read_prev", "Handler_read_rnd", "Handler_read_rnd_next")
COUNTERS = READ_COUNTERS + ("Sort_rows",)


# ----------------------------------------------------------------- câu truy vấn của Phase 1
# Viết theo dạng Hibernate sinh ra từ OrderRepository.search/countMatching và FoodRepository.findActive
# ở commit be5eb8a. Connector/J mặc định điền giá trị thẳng vào câu, nên tham số null thành "null is null".

def _literal(value):
    return "null" if value is None else (str(value) if isinstance(value, int) else f"'{value}'")


def _order_where(user_id, order_type, statuses):
    user, kind = _literal(user_id), _literal(order_type)
    status_list = ",".join(f"'{s}'" for s in statuses)
    return (f"({user} is null or o1_0.user_id={user}) and ({kind} is null or o1_0.order_type={kind}) "
            f"and o1_0.status in ({status_list})")


def _order_request(key, title, who, user_id, order_type, statuses):
    where = _order_where(user_id, order_type, statuses)
    return {
        "key": key, "title": title, "who": who,
        "queries": [
            ("list", f"select o1_0.* from orders o1_0 where {where} "
                     f"order by o1_0.created_at desc,o1_0.id desc limit {PAGE_SIZE}"),
            ("count", f"select count(o1_0.id) from orders o1_0 where {where}"),
        ],
    }


def _menu_request(key, title, category_id):
    category = _literal(category_id)
    return {
        "key": key, "title": title, "who": "khách",
        "queries": [
            ("list", "select f1_0.* from foods f1_0 where f1_0.status='ACTIVE' "
                     f"and ({category} is null or f1_0.category_id={category}) order by f1_0.id"),
        ],
    }


REQUESTS = [
    _order_request("customer_orders", "Khách xem đơn của mình", "khách", CUSTOMER_ID, None, ALL_STATUSES),
    _order_request("employee_queue", "Nhân viên mở hàng đợi (mặc định)", "nhân viên", None, None, EMPLOYEE_QUEUE),
    _order_request("pending_dine_in", "Nhân viên lọc đơn chờ tại bàn", "nhân viên", None, "DINE_IN", ("PENDING",)),
    _order_request("completed", "Nhân viên lọc đơn đã hoàn tất", "nhân viên", None, None, ("COMPLETED",)),
    _menu_request("menu_all", "Thực đơn: tất cả món", None),
    _menu_request("menu_category", "Thực đơn: theo danh mục", CATEGORY_ID),
]


# ----------------------------------------------------------------- MySQL

def connect(socket):
    return pymysql.connect(unix_socket=socket, user="root", charset="utf8mb4", autocommit=True,
                           client_flag=CLIENT.MULTI_STATEMENTS)


def run_script(conn, text):
    """Chạy một file SQL nhiều câu; lỗi ở câu nào cũng ném ra."""
    with conn.cursor() as cur:
        cur.execute(text)
        while cur.nextset():
            pass


def scalar(conn, sql):
    with conn.cursor() as cur:
        cur.execute(sql)
        return cur.fetchone()[0]


def read_counters(cur):
    names = ",".join(f"'{name}'" for name in COUNTERS)
    cur.execute(f"SHOW SESSION STATUS WHERE Variable_name IN ({names})")
    return {name: int(value) for name, value in cur.fetchall()}


def counter_delta(cur, sql):
    """Số lần đọc dòng (Handler_read_*) và số dòng phải sắp xếp của một câu, đã trừ phần của chính SHOW STATUS."""
    before = read_counters(cur)
    cur.execute(sql)
    rows = cur.fetchall()
    after = read_counters(cur)
    return rows, {name: after[name] - before[name] for name in COUNTERS}


def counter_overhead(cur):
    _, delta = counter_delta(cur, "SELECT 1")
    return delta


# ----------------------------------------------------------------- đo một trạng thái của database

def table_indexes(conn):
    with conn.cursor() as cur:
        cur.execute("""
            SELECT TABLE_NAME, INDEX_NAME, GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX)
            FROM information_schema.STATISTICS
            WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME IN ('foods', 'orders')
            GROUP BY TABLE_NAME, INDEX_NAME ORDER BY TABLE_NAME, INDEX_NAME""")
        return [{"table": t, "index": i, "columns": c} for t, i, c in cur.fetchall()]


def table_sizes(conn):
    with conn.cursor() as cur:
        cur.execute("SET SESSION information_schema_stats_expiry = 0")
        cur.execute("""
            SELECT TABLE_NAME, TABLE_ROWS, DATA_LENGTH, INDEX_LENGTH FROM information_schema.TABLES
            WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME IN ('foods', 'orders') ORDER BY TABLE_NAME""")
        return {t: {"rows_estimate": r, "data_mb": round(d / 2**20, 2), "secondary_index_mb": round(i / 2**20, 2)}
                for t, r, d, i in cur.fetchall()}


def measure_query(conn, sql, overhead):
    result = {"sql": sql}
    with conn.cursor(pymysql.cursors.DictCursor) as dcur:
        dcur.execute("EXPLAIN " + sql)
        result["explain"] = [{k: row.get(k) for k in ("table", "type", "possible_keys", "key", "rows", "Extra")}
                             for row in dcur.fetchall()]
    with conn.cursor() as cur:
        cur.execute("EXPLAIN ANALYZE " + sql)
        result["explain_analyze"] = cur.fetchone()[0]

        rows, delta = counter_delta(cur, sql)
        result["rows_returned"] = len(rows)
        result["result"] = [row[0] for row in rows]  # id của từng dòng, hoặc giá trị đếm
        result["rows_read"] = sum(delta[n] - overhead[n] for n in READ_COUNTERS)
        result["rows_sorted"] = delta["Sort_rows"] - overhead["Sort_rows"]

        for _ in range(WARMUP):
            cur.execute(sql)
            cur.fetchall()
        samples = []
        for _ in range(REPS):
            start = time.perf_counter()
            cur.execute(sql)
            cur.fetchall()
            samples.append(round((time.perf_counter() - start) * 1000, 4))
    result["times_ms"] = samples
    result["median_ms"] = round(statistics.median(samples), 4)
    result["key"] = ", ".join(sorted({row["key"] for row in result["explain"] if row["key"]})) or "(không)"
    return result


def write_cost(conn, size):
    """Thời gian thêm WRITE_ROWS đơn trong một transaction rồi rollback, để dữ liệu không đổi."""
    rows = [(size + i, 1 + i % CUSTOMERS, "PENDING", "DINE_IN", "B1", "CASH",
             "2026-12-01 12:00:00", "2026-12-01 12:00:00") for i in range(1, WRITE_ROWS + 1)]
    sql = ("INSERT INTO orders (id, user_id, status, order_type, table_number, payment_method, created_at, updated_at) "
           "VALUES (%s, %s, %s, %s, %s, %s, %s, %s)")
    samples = []
    for attempt in range(WRITE_REPS + 1):
        conn.begin()
        with conn.cursor() as cur:
            start = time.perf_counter()
            cur.executemany(sql, rows)
            elapsed = (time.perf_counter() - start) * 1000
        conn.rollback()
        if attempt:  # lần đầu là chạy nháp
            samples.append(round(elapsed, 2))
    return {"rows": WRITE_ROWS, "times_ms": samples, "median_ms": round(statistics.median(samples), 2)}


def measure_state(conn, size):
    with conn.cursor() as cur:
        overhead = counter_overhead(cur)
    state = {"indexes": table_indexes(conn), "tables": table_sizes(conn), "requests": {}}
    for request in REQUESTS:
        queries = {part: measure_query(conn, sql, overhead) for part, sql in request["queries"]}
        state["requests"][request["key"]] = {
            "queries": queries,
            "rows_read": sum(q["rows_read"] for q in queries.values()),
            "rows_sorted": sum(q["rows_sorted"] for q in queries.values()),
            "rows_returned": queries["list"]["rows_returned"],
            "median_ms": round(sum(q["median_ms"] for q in queries.values()), 4),
            "key": " / ".join(q["key"] for q in queries.values()),
        }
    state["write"] = write_cost(conn, size)
    return state


# ----------------------------------------------------------------- chạy một cỡ dữ liệu

def git_show(repo, ref, path):
    return subprocess.run(["git", "-C", repo, "show", f"{ref}:{path}"], check=True,
                          capture_output=True, text=True, encoding="utf-8").stdout


def read_file(repo, path):
    with open(os.path.join(repo, path), encoding="utf-8") as fh:
        return fh.read()


def run_size(conn, repo, size):
    log(f"cỡ {size:,} đơn: tạo bảng Phase 1 và nạp dữ liệu")
    run_script(conn, f"DROP DATABASE IF EXISTS {DATABASE}; CREATE DATABASE {DATABASE}; USE {DATABASE};")
    run_script(conn, git_show(repo, PHASE1_COMMIT, PHASE1_SCHEMA))
    run_script(conn, f"SET @orders = {size}, @customers = {CUSTOMERS}, @active_queue = {ACTIVE_QUEUE};")
    start = time.perf_counter()
    run_script(conn, read_file(repo, DATA_FILE))
    load_seconds = round(time.perf_counter() - start, 1)
    orders = scalar(conn, "SELECT COUNT(*) FROM orders")
    if orders != size:
        raise RuntimeError(f"Nạp {orders} đơn, cần {size}")

    log(f"cỡ {size:,}: đo bản Phase 1")
    before = measure_state(conn, size)

    log(f"cỡ {size:,}: chạy {UPGRADE_FILE}")
    start = time.perf_counter()
    run_script(conn, read_file(repo, UPGRADE_FILE))
    upgrade_seconds = round(time.perf_counter() - start, 1)
    run_script(conn, "ANALYZE TABLE foods, orders;")

    log(f"cỡ {size:,}: đo lại sau khi thêm index")
    after = measure_state(conn, size)

    same = {key: all(before["requests"][key]["queries"][p]["result"] == after["requests"][key]["queries"][p]["result"]
                     for p in before["requests"][key]["queries"])
            for key in before["requests"]}
    return {"orders": size, "load_seconds": load_seconds, "upgrade_seconds": upgrade_seconds,
            "before": before, "after": after, "same_result": same}


# ----------------------------------------------------------------- kết luận

def percent_cut(before, after):
    return round(100 * (1 - after / before), 1) if before else 0.0


def judge(results, upgrade_text):
    sizes = sorted(results)
    largest = sizes[-1]
    judge_size = JUDGE_SIZE if JUDGE_SIZE in results else largest
    requests = {}
    for request in REQUESTS:
        key = request["key"]
        worst = results[largest]["before"]["requests"][key]
        problem = worst["rows_read"] >= PROBLEM_FACTOR * max(1, worst["rows_returned"])
        b = results[judge_size]["before"]["requests"][key]
        a = results[judge_size]["after"]["requests"][key]
        rows_cut, time_cut = percent_cut(b["rows_read"], a["rows_read"]), percent_cut(b["median_ms"], a["median_ms"])
        same = all(results[s]["same_result"][key] for s in sizes)
        if not same:
            verdict = "Kết quả trả về bị đổi"
        elif not problem:
            verdict = "Không có vấn đề, không xét"
        elif rows_cut >= ROWS_CUT_PERCENT and time_cut >= TIME_CUT_PERCENT:
            verdict = "Đạt"
        else:
            verdict = "Không đạt"
        used = {k.strip() for q in a["queries"].values() for k in q["key"].split(",") if k.strip() != "(không)"}
        requests[key] = {"problem": problem, "rows_cut_percent": rows_cut, "time_cut_percent": time_cut,
                         "same_result": same, "verdict": verdict, "indexes_after": sorted(used),
                         "read_per_returned_largest": round(worst["rows_read"] / max(1, worst["rows_returned"]), 1)}

    indexes = {}
    for name in re.findall(r"CREATE INDEX `(\w+)`", upgrade_text):
        users = [k for k, r in requests.items() if name in r["indexes_after"]]
        problem_users = [k for k in users if requests[k]["problem"]]
        if any(requests[k]["verdict"] == "Đạt" for k in problem_users):
            verdict = "Đáng giữ"
        elif problem_users:
            verdict = "Chưa đạt ngưỡng"
        else:
            verdict = "Không cần (không yêu cầu nào có vấn đề dùng nó)"
        indexes[name] = {"used_by": users, "verdict": verdict}
    return {"largest_size": largest, "judge_size": judge_size, "requests": requests, "indexes": indexes}


# ----------------------------------------------------------------- báo cáo

def fmt(value):
    """Số kiểu Việt Nam: dấu chấm ngăn hàng nghìn, dấu phẩy thập phân."""
    if isinstance(value, float):
        text = f"{value:,.2f}" if abs(value) < 100 else f"{value:,.0f}"
    elif isinstance(value, int):
        text = f"{value:,}"
    else:
        return str(value)
    return text.replace(",", " ").replace(".", ",").replace(" ", ".")


def report(data):
    env, results, verdict = data["environment"], data["results"], data["verdict"]
    sizes = sorted(results)
    titles = {r["key"]: r["title"] for r in REQUESTS}
    out = ["# Kết quả thí nghiệm index", ""]
    if set(sizes) != set(SIZES):
        out += ["> Chạy thử với cỡ dữ liệu rút gọn, không dùng để kết luận.", ""]
    out += [f"MySQL {env['mysql']}, {env['cpus']} CPU, buffer pool {env['buffer_pool_mb']} MB. "
            f"Mỗi câu chạy nháp {WARMUP} lần, đo {REPS} lần, lấy trung vị. "
            "\"Dòng đọc\" là tổng các lần MySQL đọc một dòng từ bảng hoặc index (Handler_read_*). "
            "Mỗi yêu cầu gồm câu lấy trang 20 dòng và câu đếm tổng đi kèm, như app Phase 1.", ""]

    out += ["## Bước 1: Phase 1", "", "Index có sẵn trong Phase 1 (gồm index MySQL tự tạo cho khóa ngoại):", ""]
    out += [f"- `{i['table']}.{i['index']}` ({i['columns']})" for i in results[sizes[0]]["before"]["indexes"]]
    out += ["", "| Yêu cầu | " + " | ".join(f"{fmt(s)} đơn" for s in sizes) + " | Index dùng |",
            "|---|" + "---|" * len(sizes) + "---|"]
    for key, title in titles.items():
        cells = [f"{fmt(results[s]['before']['requests'][key]['rows_read'])} dòng đọc, "
                 f"{fmt(results[s]['before']['requests'][key]['median_ms'])} ms" for s in sizes]
        out.append(f"| {title} | " + " | ".join(cells) + f" | {results[sizes[-1]]['before']['requests'][key]['key']} |")

    out += ["", "## Bước 3: trước và sau khi chạy file nâng cấp", ""]
    for s in sizes:
        r = results[s]
        out += [f"### {fmt(s)} đơn", "", "| Yêu cầu | Dòng đọc trước → sau | Dòng sắp xếp trước → sau | "
                "Thời gian trước → sau (ms) | Index dùng sau | Kết quả giống |", "|---|---|---|---|---|---|"]
        for key, title in titles.items():
            b, a = r["before"]["requests"][key], r["after"]["requests"][key]
            out.append(f"| {title} | {fmt(b['rows_read'])} → {fmt(a['rows_read'])} | "
                       f"{fmt(b['rows_sorted'])} → {fmt(a['rows_sorted'])} | "
                       f"{fmt(b['median_ms'])} → {fmt(a['median_ms'])} | {a['key']} | "
                       f"{'có' if r['same_result'][key] else '**không**'} |")
        out.append("")

    out += ["## Đối chiếu ngưỡng", "",
            f"Có vấn đề: ở {fmt(verdict['largest_size'])} đơn, Phase 1 đọc ít nhất {PROBLEM_FACTOR} lần số dòng trả về. "
            f"Đạt: ở {fmt(verdict['judge_size'])} đơn, dòng đọc giảm ít nhất {ROWS_CUT_PERCENT}%, thời gian giảm ít nhất "
            f"{TIME_CUT_PERCENT}%, kết quả giống hệt ở mọi cỡ.", "",
            "| Yêu cầu | Đọc / trả về (Phase 1, cỡ lớn nhất) | Có vấn đề | Dòng đọc giảm | Thời gian giảm | Kết luận |",
            "|---|---|---|---|---|---|"]
    for key, title in titles.items():
        v = verdict["requests"][key]
        out.append(f"| {title} | {fmt(v['read_per_returned_largest'])} lần | {'có' if v['problem'] else 'không'} | "
                   f"{fmt(v['rows_cut_percent'])}% | {fmt(v['time_cut_percent'])}% | {v['verdict']} |")
    out += ["", "| Index | Yêu cầu dùng nó | Kết luận |", "|---|---|---|"]
    for name, v in verdict["indexes"].items():
        out.append(f"| `{name}` | {', '.join(titles[k] for k in v['used_by']) or '(không)'} | {v['verdict']} |")

    out += ["", "## Cái giá của index", "",
            f"| Cỡ | Thêm {fmt(WRITE_ROWS)} đơn trước → sau (ms) | Dung lượng index phụ của `orders` trước → sau (MB) |",
            "|---|---|---|"]
    for s in sizes:
        r = results[s]
        out.append(f"| {fmt(s)} | {fmt(r['before']['write']['median_ms'])} → {fmt(r['after']['write']['median_ms'])} | "
                   f"{fmt(r['before']['tables']['orders']['secondary_index_mb'])} → "
                   f"{fmt(r['after']['tables']['orders']['secondary_index_mb'])} |")
    return "\n".join(out) + "\n"


def plans(data):
    out = []
    for size, result in sorted(data["results"].items()):
        for stage in ("before", "after"):
            for key, request in result[stage]["requests"].items():
                for part, q in request["queries"].items():
                    out += [f"===== {fmt(size)} đơn | {'trước' if stage == 'before' else 'sau'} | {key} | {part}",
                            q["sql"], q["explain_analyze"].rstrip(), ""]
    return "\n".join(out)


# ----------------------------------------------------------------- chạy

def log(message):
    print(f"[index {datetime.datetime.now():%H:%M:%S}] {message}", flush=True)


def environment(conn, repo):
    def git(*args):
        return subprocess.run(["git", "-C", repo, *args], capture_output=True, text=True).stdout.strip()
    return {
        "mysql": scalar(conn, "SELECT VERSION()"),
        "buffer_pool_mb": scalar(conn, "SELECT @@innodb_buffer_pool_size") // 2**20,
        "cpus": os.cpu_count(), "platform": platform.platform(), "python": platform.python_version(),
        "repo_commit": git("rev-parse", "--short", "HEAD"), "phase1_commit": PHASE1_COMMIT,
        "upgrade_sha256": hashlib.sha256(read_file(repo, UPGRADE_FILE).encode()).hexdigest(),
        "started_at": datetime.datetime.now(datetime.timezone.utc).isoformat(timespec="seconds"),
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--repo", required=True)
    parser.add_argument("--out", required=True)
    parser.add_argument("--socket", default="/tmp/byteme-index-mysql.sock")
    parser.add_argument("--sizes", default=",".join(map(str, SIZES)))
    args = parser.parse_args()
    sizes = [int(s) for s in args.sizes.split(",")]
    os.makedirs(args.out, exist_ok=True)

    conn = connect(args.socket)
    data = {"environment": environment(conn, args.repo),
            "settings": {"customers": CUSTOMERS, "active_queue": ACTIVE_QUEUE, "customer_id": CUSTOMER_ID,
                         "category_id": CATEGORY_ID, "page_size": PAGE_SIZE, "warmup": WARMUP, "reps": REPS,
                         "write_rows": WRITE_ROWS, "write_reps": WRITE_REPS, "problem_factor": PROBLEM_FACTOR,
                         "judge_size": JUDGE_SIZE, "rows_cut_percent": ROWS_CUT_PERCENT,
                         "time_cut_percent": TIME_CUT_PERCENT},
            "results": {}}
    for size in sizes:
        data["results"][size] = run_size(conn, args.repo, size)
        with open(os.path.join(args.out, "results.json"), "w", encoding="utf-8") as fh:
            json.dump(data, fh, ensure_ascii=False, indent=1)  # lưu dần, chết giữa chừng vẫn còn phần đã đo
    data["verdict"] = judge(data["results"], read_file(args.repo, UPGRADE_FILE))
    data["environment"]["finished_at"] = datetime.datetime.now(datetime.timezone.utc).isoformat(timespec="seconds")

    with open(os.path.join(args.out, "results.json"), "w", encoding="utf-8") as fh:
        json.dump(data, fh, ensure_ascii=False, indent=1)
    with open(os.path.join(args.out, "results.md"), "w", encoding="utf-8") as fh:
        fh.write(report(data))
    with open(os.path.join(args.out, "plans.txt"), "w", encoding="utf-8") as fh:
        fh.write(plans(data))
    log("HOÀN TẤT")


if __name__ == "__main__":
    main()

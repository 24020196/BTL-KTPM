"""Phase 2 BOLA (72 role-operation combinations), cross-owner, and Gatekeeper boundary check.

Runs against the live Gatekeeper (:8080) -> Backend (:8081) stack using stdlib only.
"""

import http.client
import json
import os
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

BASE_URL = os.environ.get("BASE_URL", "http://127.0.0.1:8080").rstrip("/")
BACKEND_DIRECT_URL = os.environ.get("BACKEND_DIRECT_URL", "http://127.0.0.1:8081").rstrip("/")
OUTPUT_PATH = os.environ.get("OUTPUT_PATH", "/kaggle/working/bola-phase2-results.json")

SEED_PASSWORD = os.environ.get("SEED_PASSWORD", "ByteMeDemo!2026")
ROLES = ("anonymous", "CUSTOMER", "EMPLOYEE", "ADMIN")


def http_call(url, method="GET", token=None, body=None, raw_bytes=None, timeout=15):
    data = raw_bytes
    headers = {}
    if data is None and body is not None:
        data = json.dumps(body).encode("utf-8")
        headers["Content-Type"] = "application/json"
    elif raw_bytes is not None:
        headers["Content-Type"] = "application/json"
    if token:
        headers["Authorization"] = f"Bearer {token}"

    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            raw = resp.read().decode("utf-8", errors="replace")
            return resp.status, safe_json(raw)
    except urllib.error.HTTPError as err:
        raw = err.read().decode("utf-8", errors="replace")
        return err.code, safe_json(raw)


def safe_json(text):
    if not text:
        return None
    try:
        return json.loads(text)
    except ValueError:
        return None


def login(email):
    status, data = http_call(
        f"{BASE_URL}/api/auth/token",
        method="POST",
        body={"email": email, "password": SEED_PASSWORD},
    )
    if status != 200 or not data or not data.get("accessToken"):
        raise RuntimeError(f"Login failed for {email}: status={status}, body={data}")
    return data["accessToken"]


def main():
    tokens = {
        "anonymous": None,
        "CUSTOMER": login("an.customer@byteme.example"),
        "CUSTOMER_B": login("binh.customer@byteme.example"),
        "EMPLOYEE": login("huong.employee@byteme.example"),
        "ADMIN": login("admin@byteme.example"),
    }

    matrix_results = []
    cross_owner_results = []
    boundary_results = []
    findings = []

    def record(bucket, name, expected_statuses, actual_status, detail=""):
        ok = actual_status in expected_statuses
        entry = {
            "name": name,
            "expected": list(expected_statuses),
            "actual": actual_status,
            "pass": ok,
            "detail": detail,
        }
        bucket.append(entry)
        if not ok:
            findings.append(entry)

    ts = int(time.time() * 1000)
    unique_idx = 0

    def next_tag():
        nonlocal unique_idx
        unique_idx += 1
        return f"{ts}-{unique_idx}"

    # Disposable food created by ADMIN for UC07/UC08 (tested after disallowed roles)
    status, created_food = http_call(
        f"{BASE_URL}/api/foods",
        method="POST",
        token=tokens["ADMIN"],
        body={
            "categoryId": 1,
            "name": f"BOLA Probe Food {next_tag()}",
            "description": "Disposable food for BOLA verification",
            "price": 30000,
            "stockQuantity": 25,
            "status": "ACTIVE",
        },
    )
    if status != 201 or not created_food or "id" not in created_food:
        raise RuntimeError(f"Failed creating disposable food: {status} {created_food}")
    food_id = created_food["id"]

    # Disposable PENDING orders for CUSTOMER (an) for UC14, UC15, UC16, UC17
    def create_order_for_customer():
        st_add, _ = http_call(
            f"{BASE_URL}/api/cart/items",
            method="POST",
            token=tokens["CUSTOMER"],
            body={"foodId": 11, "quantity": 1},
        )
        if st_add != 200:
            raise RuntimeError(f"Add to cart failed before order creation: {st_add}")
        st_ord, ord_body = http_call(
            f"{BASE_URL}/api/orders",
            method="POST",
            token=tokens["CUSTOMER"],
            body={
                "orderType": "DINE_IN",
                "tableNumber": "B09",
                "paymentMethod": "CASH",
                "note": f"BOLA order {next_tag()}",
            },
        )
        if st_ord != 201 or not ord_body or "id" not in ord_body:
            raise RuntimeError(f"Order creation failed: {st_ord} {ord_body}")
        return ord_body["id"]

    order_for_read = create_order_for_customer()
    order_for_cancel = create_order_for_customer()
    order_for_confirm = create_order_for_customer()
    order_for_status = create_order_for_customer()

    # Disposable cart item for CUSTOMER (an) for UC11/UC12 (created AFTER checkouts above so it is not cleared)
    status, cart_res = http_call(
        f"{BASE_URL}/api/cart/items",
        method="POST",
        token=tokens["CUSTOMER"],
        body={"foodId": 11, "quantity": 1},
    )
    if status != 200 or not cart_res or not cart_res.get("items"):
        raise RuntimeError(f"Failed creating disposable cart item: {status} {cart_res}")
    cart_item_id = next(i["id"] for i in cart_res["items"] if i["food"]["id"] == 11)

    # 18 UC x 4 roles = 72 matrix checks
    for role in ROLES:
        tok = tokens[role]

        # UC01: POST /api/auth/register (public)
        tag = next_tag()
        phone_tail = str(10000000 + (unique_idx * 977) % 89999999).zfill(8)
        st, _ = http_call(
            f"{BASE_URL}/api/auth/register",
            method="POST",
            token=tok,
            body={
                "fullName": f"Bola Check {tag}",
                "email": f"bola-{tag}@example.com",
                "phone": f"09{phone_tail}",
                "password": "BolaPassword123!",
                "confirmPassword": "BolaPassword123!",
            },
        )
        record(matrix_results, f"UC01 register [{role}]", {201}, st)

        # UC02: POST /api/auth/token (public)
        st, _ = http_call(
            f"{BASE_URL}/api/auth/token",
            method="POST",
            token=tok,
            body={"email": "an.customer@byteme.example", "password": SEED_PASSWORD},
        )
        record(matrix_results, f"UC02 token [{role}]", {200}, st)

        # UC03: GET /api/foods?categoryId=1 (public)
        st, _ = http_call(f"{BASE_URL}/api/foods?categoryId=1", token=tok)
        record(matrix_results, f"UC03 listFoods [{role}]", {200}, st)

        # UC04: GET /api/foods/1 (public)
        st, _ = http_call(f"{BASE_URL}/api/foods/1", token=tok)
        record(matrix_results, f"UC04 getFood [{role}]", {200}, st)

        # UC05: GET /api/foods/search?q=phở (public)
        st, _ = http_call(f"{BASE_URL}/api/foods/search?q=ph%E1%BB%9F", token=tok)
        record(matrix_results, f"UC05 searchFoods [{role}]", {200}, st)

        # UC06: POST /api/foods (ADMIN only)
        exp = {201} if role == "ADMIN" else ({401} if role == "anonymous" else {403})
        st, _ = http_call(
            f"{BASE_URL}/api/foods",
            method="POST",
            token=tok,
            body={
                "categoryId": 1,
                "name": f"BOLA UC06 {next_tag()}",
                "description": "UC06 check",
                "price": 25000,
                "stockQuantity": 10,
                "status": "ACTIVE",
            },
        )
        record(matrix_results, f"UC06 createFood [{role}]", exp, st)

        # UC07: PUT /api/foods/{id} (ADMIN only)
        exp = {200} if role == "ADMIN" else ({401} if role == "anonymous" else {403})
        st, _ = http_call(
            f"{BASE_URL}/api/foods/{food_id}",
            method="PUT",
            token=tok,
            body={
                "categoryId": 1,
                "name": f"BOLA Probe Food Updated {next_tag()}",
                "description": "Updated",
                "price": 32000,
                "stockQuantity": 20,
                "status": "ACTIVE",
            },
        )
        record(matrix_results, f"UC07 updateFood [{role}]", exp, st)

        # UC09: GET /api/cart (CUSTOMER only)
        exp = {200} if role == "CUSTOMER" else ({401} if role == "anonymous" else {403})
        st, _ = http_call(f"{BASE_URL}/api/cart", token=tok)
        record(matrix_results, f"UC09 getCart [{role}]", exp, st)

        # UC10: POST /api/cart/items (CUSTOMER only)
        exp = {200} if role == "CUSTOMER" else ({401} if role == "anonymous" else {403})
        st, _ = http_call(
            f"{BASE_URL}/api/cart/items",
            method="POST",
            token=tok,
            body={"foodId": 11, "quantity": 1},
        )
        record(matrix_results, f"UC10 addCartItem [{role}]", exp, st)

        # UC11: PUT /api/cart/items/{cartItemId} (CUSTOMER only)
        exp = {200} if role == "CUSTOMER" else ({401} if role == "anonymous" else {403})
        st, _ = http_call(
            f"{BASE_URL}/api/cart/items/{cart_item_id}",
            method="PUT",
            token=tok,
            body={"quantity": 2},
        )
        record(matrix_results, f"UC11 updateCartItem [{role}]", exp, st)

        # UC14: GET /api/orders/{orderId} (CUSTOMER owner or EMPLOYEE)
        exp = {200} if role in ("CUSTOMER", "EMPLOYEE") else ({401} if role == "anonymous" else {403})
        st, _ = http_call(f"{BASE_URL}/api/orders/{order_for_read}", token=tok)
        record(matrix_results, f"UC14 getOrder [{role}]", exp, st)

        # UC18: GET /api/orders (CUSTOMER or EMPLOYEE)
        exp = {200} if role in ("CUSTOMER", "EMPLOYEE") else ({401} if role == "anonymous" else {403})
        st, _ = http_call(f"{BASE_URL}/api/orders?page=0&size=20", token=tok)
        record(matrix_results, f"UC18 listOrders [{role}]", exp, st)

    # UC08, UC12, UC13, UC15, UC16, UC17: run mutating/clearing UCs in safe order
    for role in ("anonymous", "CUSTOMER", "EMPLOYEE", "ADMIN"):
        tok = tokens[role]
        exp = {204} if role == "ADMIN" else ({401} if role == "anonymous" else {403})
        if role != "ADMIN":
            st, _ = http_call(f"{BASE_URL}/api/foods/{food_id}", method="DELETE", token=tok)
            record(matrix_results, f"UC08 deleteFood [{role}]", exp, st)
    st, _ = http_call(f"{BASE_URL}/api/foods/{food_id}", method="DELETE", token=tokens["ADMIN"])
    record(matrix_results, "UC08 deleteFood [ADMIN]", {204}, st)

    for role in ("anonymous", "EMPLOYEE", "ADMIN", "CUSTOMER"):
        tok = tokens[role]
        exp = {200} if role == "CUSTOMER" else ({401} if role == "anonymous" else {403})
        st, _ = http_call(f"{BASE_URL}/api/cart/items/{cart_item_id}", method="DELETE", token=tok)
        record(matrix_results, f"UC12 removeCartItem [{role}]", exp, st)

    for role in ("anonymous", "EMPLOYEE", "ADMIN", "CUSTOMER"):
        tok = tokens[role]
        if role == "CUSTOMER":
            st_prep, _ = http_call(
                f"{BASE_URL}/api/cart/items",
                method="POST",
                token=tok,
                body={"foodId": 11, "quantity": 1},
            )
            if st_prep != 200:
                raise RuntimeError(f"Failed prepping cart for UC13 [CUSTOMER]: {st_prep}")
        exp = {201} if role == "CUSTOMER" else ({401} if role == "anonymous" else {403})
        st, _ = http_call(
            f"{BASE_URL}/api/orders",
            method="POST",
            token=tok,
            body={"orderType": "DINE_IN", "tableNumber": "B05", "paymentMethod": "CASH"},
        )
        record(matrix_results, f"UC13 createOrder [{role}]", exp, st)

    for role in ("anonymous", "EMPLOYEE", "ADMIN", "CUSTOMER"):
        tok = tokens[role]
        exp = {200} if role == "CUSTOMER" else ({401} if role == "anonymous" else {403})
        st, _ = http_call(f"{BASE_URL}/api/orders/{order_for_cancel}", method="DELETE", token=tok)
        record(matrix_results, f"UC15 cancelOrder [{role}]", exp, st)

    for role in ("anonymous", "CUSTOMER", "ADMIN", "EMPLOYEE"):
        tok = tokens[role]
        exp = {200} if role == "EMPLOYEE" else ({401} if role == "anonymous" else {403})
        st, _ = http_call(f"{BASE_URL}/api/orders/{order_for_confirm}/confirm", method="POST", token=tok)
        record(matrix_results, f"UC16 confirmOrder [{role}]", exp, st)

    for role in ("anonymous", "CUSTOMER", "ADMIN", "EMPLOYEE"):
        tok = tokens[role]
        exp = {200} if role == "EMPLOYEE" else ({401} if role == "anonymous" else {403})
        st, _ = http_call(
            f"{BASE_URL}/api/orders/{order_for_status}/status",
            method="PUT",
            token=tok,
            body={"status": "CONFIRMED"},
        )
        record(matrix_results, f"UC17 updateOrderStatus [{role}]", exp, st)

    # 6 Cross-Owner BOLA checks (CUSTOMER A = id 4, CUSTOMER B = id 5; seed order 1001=user 4, 1008=user 5, cart_item 4=cart 2/user 5)
    st, _ = http_call(f"{BASE_URL}/api/orders/1008", token=tokens["CUSTOMER"])
    record(cross_owner_results, "CrossOwner CUSTOMER_A GET order_1008 (B)", {403}, st)

    st, _ = http_call(f"{BASE_URL}/api/orders/1008", method="DELETE", token=tokens["CUSTOMER"])
    record(cross_owner_results, "CrossOwner CUSTOMER_A DELETE order_1008 (B)", {403}, st)

    st, _ = http_call(
        f"{BASE_URL}/api/cart/items/4",
        method="PUT",
        token=tokens["CUSTOMER"],
        body={"quantity": 2},
    )
    record(cross_owner_results, "CrossOwner CUSTOMER_A PUT cart_item_4 (B)", {403, 404}, st)

    st, _ = http_call(f"{BASE_URL}/api/cart/items/4", method="DELETE", token=tokens["CUSTOMER"])
    record(cross_owner_results, "CrossOwner CUSTOMER_A DELETE cart_item_4 (B)", {403, 404}, st)

    st, _ = http_call(f"{BASE_URL}/api/orders/1001", token=tokens["CUSTOMER_B"])
    record(cross_owner_results, "CrossOwner CUSTOMER_B GET order_1001 (A)", {403}, st)

    st, _ = http_call(f"{BASE_URL}/api/orders/1001", method="DELETE", token=tokens["CUSTOMER_B"])
    record(cross_owner_results, "CrossOwner CUSTOMER_B DELETE order_1001 (A)", {403}, st)

    # 8 Phase 2 Gatekeeper & Actuator security boundary checks
    st, _ = http_call(f"{BACKEND_DIRECT_URL}/api/foods")
    record(boundary_results, "Direct bypass :8081/api/foods", {403}, st)

    st, _ = http_call(f"{BACKEND_DIRECT_URL}/actuator/health")
    record(boundary_results, "Direct bypass :8081/actuator/health", {403}, st)

    st, _ = http_call(f"{BASE_URL}/api/cart", token="invalid.jwt.token")
    record(boundary_results, "Edge invalid JWT /api/cart", {401}, st)

    oversized = b'{"email":"' + (b"a" * (1100 * 1024)) + b'","password":"x"}'
    parsed = urllib.parse.urlparse(BASE_URL)
    conn = http.client.HTTPConnection(parsed.hostname, parsed.port or 80, timeout=15)
    try:
        conn.putrequest("POST", "/api/auth/token")
        conn.putheader("Content-Type", "application/json")
        conn.putheader("Content-Length", str(len(oversized)))
        conn.endheaders()
        try:
            conn.send(oversized)
        except (BrokenPipeError, ConnectionResetError):
            pass
        resp = conn.getresponse()
        st = resp.status
        resp.read()
    finally:
        conn.close()
    record(boundary_results, "Edge oversized body > 1MB", {413}, st)

    for role, exp in (("anonymous", {401}), ("CUSTOMER", {403}), ("EMPLOYEE", {403}), ("ADMIN", {200})):
        st, _ = http_call(f"{BASE_URL}/actuator/metrics/auth.bcrypt.active", token=tokens[role])
        record(boundary_results, f"Actuator metrics RBAC [{role}]", exp, st)

    summary = {
        "matrix_total": len(matrix_results),
        "matrix_passed": sum(1 for r in matrix_results if r["pass"]),
        "cross_owner_total": len(cross_owner_results),
        "cross_owner_passed": sum(1 for r in cross_owner_results if r["pass"]),
        "boundary_total": len(boundary_results),
        "boundary_passed": sum(1 for r in boundary_results if r["pass"]),
        "findings_count": len(findings),
        "passed": len(findings) == 0 and len(matrix_results) == 72,
        "findings": findings,
        "matrix_results": matrix_results,
        "cross_owner_results": cross_owner_results,
        "boundary_results": boundary_results,
    }

    with open(OUTPUT_PATH, "w", encoding="utf-8") as fh:
        json.dump(summary, fh, indent=2)

    print(
        f"BOLA Phase 2 Check: matrix={summary['matrix_passed']}/{summary['matrix_total']}, "
        f"cross_owner={summary['cross_owner_passed']}/{summary['cross_owner_total']}, "
        f"boundary={summary['boundary_passed']}/{summary['boundary_total']}, "
        f"findings={summary['findings_count']}"
    )
    if not summary["passed"]:
        print("FAILURES:", json.dumps(findings, indent=2))
        sys.exit(1)


if __name__ == "__main__":
    main()

"""Tạo file .env cho Docker Compose từ .env.example, sinh ngẫu nhiên các bí mật còn để trống.

Chạy từ gốc repo:  python scripts/generate-env.py
Không ghi đè .env đã có và không in giá trị bí mật ra màn hình.
"""
import secrets
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
EXAMPLE = ROOT / ".env.example"
TARGET = ROOT / ".env"
SECRET_KEYS = ("DB_PASSWORD", "DB_ROOT_PASSWORD", "GATEWAY_SHARED_SECRET")


def main() -> int:
    if TARGET.exists():
        print(".env đã tồn tại, giữ nguyên. Muốn tạo lại thì xóa .env trước "
              "(nếu đổi mật khẩu DB, chạy thêm 'docker compose down -v' để tạo lại dữ liệu MySQL).")
        return 0
    lines = []
    for line in EXAMPLE.read_text(encoding="utf-8").splitlines():
        key, sep, value = line.partition("=")
        if sep and key.strip() in SECRET_KEYS and not value.strip():
            line = f"{key}={secrets.token_urlsafe(32)}"
        lines.append(line)
    TARGET.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"Đã tạo .env, sinh ngẫu nhiên: {', '.join(SECRET_KEYS)}.")
    return 0


if __name__ == "__main__":
    sys.exit(main())

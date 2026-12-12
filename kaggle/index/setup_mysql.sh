#!/usr/bin/env bash
# Cài và chạy MySQL 8.4 bản chính thức của Oracle (bản rút gọn cho Linux), đúng dòng 8.4 mà app dùng.
# Không dùng apt mysql-server vì Ubuntu chỉ có bản 8.0.
# Lỗi ở bất kỳ bước nào thì dừng hẳn: không lặng lẽ chạy bằng bản MySQL khác.
#
# Dùng: bash setup_mysql.sh            (cài nếu chưa có, rồi khởi động)
# Sau khi chạy xong: socket ở $SOCKET, đăng nhập root không mật khẩu (chỉ trong máy đo).
set -euo pipefail

VERSION="8.4.10"
SHA256="8ba0d1324e10c12037f5a409ed7bc05f2a1c5f8ea6031612b59e58a80ba74242"
FILE="mysql-${VERSION}-linux-glibc2.17-x86_64-minimal.tar.xz"
URL="https://cdn.mysql.com/Downloads/MySQL-8.4/${FILE}"

BASE="${MYSQL_BASE:-/opt/mysql-${VERSION}}"
DATA="${MYSQL_DATA:-/tmp/byteme-index-mysql}"
SOCKET="${MYSQL_SOCKET:-/tmp/byteme-index-mysql.sock}"
# Đủ để 1.000.000 đơn nằm hết trong RAM: bài đo xét đường "đã nóng", không đo đọc ổ đĩa.
BUFFER_POOL="${MYSQL_BUFFER_POOL:-4G}"

log() { echo "[mysql] $*"; }

if [ ! -x "${BASE}/bin/mysqld" ]; then
    log "tải ${FILE}"
    curl -fsSL --retry 3 -o "/tmp/${FILE}" "${URL}"
    echo "${SHA256}  /tmp/${FILE}" | sha256sum -c -
    mkdir -p "${BASE}"
    tar -xJf "/tmp/${FILE}" -C "${BASE}" --strip-components=1
    rm -f "/tmp/${FILE}"
fi

# Thư viện hệ thống mà mysqld cần. Ubuntu 24.04 đổi tên libaio1 thành libaio1t64.
missing() { ldd "${BASE}/bin/mysqld" | awk '/not found/ {print $1}'; }
if [ -n "$(missing)" ]; then
    log "cài thư viện còn thiếu: $(missing | tr '\n' ' ')"
    export DEBIAN_FRONTEND=noninteractive
    apt-get update -qq
    apt-get install -y -qq libaio1t64 libnuma1 >/dev/null 2>&1 || apt-get install -y -qq libaio1 libnuma1 >/dev/null
    if [ ! -e /usr/lib/x86_64-linux-gnu/libaio.so.1 ] && [ -e /usr/lib/x86_64-linux-gnu/libaio.so.1t64 ]; then
        ln -s /usr/lib/x86_64-linux-gnu/libaio.so.1t64 /usr/lib/x86_64-linux-gnu/libaio.so.1
    fi
    ldconfig
    if [ -n "$(missing)" ]; then
        log "vẫn thiếu thư viện: $(missing | tr '\n' ' ')"
        exit 1
    fi
fi

# Dùng mysqladmin vì trình khách `mysql` của bản này cần libncurses5, Ubuntu 24.04 không còn.
# Phần đo dùng PyMySQL nên không cần trình khách.
ADMIN=("${BASE}/bin/mysqladmin" --no-defaults -uroot --socket="${SOCKET}")

if "${ADMIN[@]}" ping >/dev/null 2>&1; then
    log "đã chạy sẵn"
else
    rm -rf "${DATA}"
    mkdir -p "${DATA}"
    "${BASE}/bin/mysqld" --no-defaults --initialize-insecure --user=root \
        --basedir="${BASE}" --datadir="${DATA}/data" --log-error="${DATA}/init.err"
    # Cấu hình mặc định của 8.4, chỉ đổi bộ nhớ đệm, cổng và socket.
    setsid "${BASE}/bin/mysqld" --no-defaults --user=root \
        --basedir="${BASE}" --datadir="${DATA}/data" --socket="${SOCKET}" --port=3310 \
        --mysqlx=OFF --innodb-buffer-pool-size="${BUFFER_POOL}" \
        --log-error="${DATA}/mysqld.err" --pid-file="${DATA}/mysqld.pid" </dev/null >/dev/null 2>&1 &
    for _ in $(seq 1 120); do
        if "${ADMIN[@]}" ping >/dev/null 2>&1; then break; fi
        sleep 1
    done
    if ! "${ADMIN[@]}" ping >/dev/null 2>&1; then
        log "không khởi động được, xem ${DATA}/mysqld.err"
        tail -n 30 "${DATA}/mysqld.err" || true
        exit 1
    fi
fi

running="$("${ADMIN[@]}" version | awk '/^Server version/ {print $3}')"
case "${running}" in
    8.4.*) log "MySQL ${running} sẵn sàng, socket ${SOCKET}" ;;
    *) log "phiên bản không đúng: ${running}"; exit 1 ;;
esac

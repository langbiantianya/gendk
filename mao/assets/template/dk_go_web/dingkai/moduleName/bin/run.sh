#!/usr/bin/env bash

shell_path=$(cd "$(dirname "$0")/../" && pwd)
PRODUCT_NAME=$(basename "$(dirname "${shell_path}")")
MODULE_NAME=$(basename "${shell_path}")
log_path="${DINGKAI_BASE}/logs/${PRODUCT_NAME}/${MODULE_NAME}"
mkdir -p "${log_path}"

# 按 hosts.host_name 的顺序查找当前主机，第一个命中的环境键作为 Go 配置 Profile。
config_file="${DINGKAI_BASE}/program/${PRODUCT_NAME}/construction_blueprint/blueprint_2_1/config.yaml"
host_short=$(hostname -s)
host_fqdn=$(hostname -f 2>/dev/null || hostname)
if [ ! -f "${config_file}" ]; then
    echo "cannot detect env: config file not found: ${config_file}" >&2
    exit 1
fi

activite_profile=$(awk -v hshort="${host_short}" -v hfqdn="${host_fqdn}" '
    /^[[:space:]]*#/ { next }
    /^hosts:/ { in_hosts = 1; next }
    in_hosts && /^[^[:space:]#]/ { exit }
    in_hosts && /^  type:[[:space:]]+/ { line = $0; sub(/^  type:[[:space:]]*/, "", line); type = line; next }
    in_hosts && /^  host_name:/ { in_hn = 1; next }
    in_hn && /^    [^[:space:]]/ { key = $0; sub(/^[[:space:]]*/, "", key); sub(/:.*/, "", key); next }
    in_hn && /^      - / {
        item = $0; sub(/^[[:space:]]*-[[:space:]]*/, "", item)
        if (type == "re") {
            pat = item
            sub(/^\^/, "", pat)
            sub(/\$$/, "", pat)
            if (match(hfqdn, "^" pat "$")) { print key; exit }
        } else if (index(item, ".") > 0) {
            if (hfqdn == item) { print key; exit }
        } else {
            if (hshort == item) { print key; exit }
        }
    }
    ' "${config_file}")
if [ -z "${activite_profile}" ]; then
    echo "WARN: cannot detect env for host ${host_fqdn}, fallback to prod" >&2
    activite_profile=prod
fi
export ACTIVITE_PROFILE="${activite_profile}"

# 部署后的运行日志只由 server.exe 写入 log_path/app.log。
# 丢弃启动器输出，避免 stdout/stderr 再写入其他日志文件。
nohup bash "${shell_path}/bin/start_web.sh" "${log_path}" >/dev/null 2>&1 </dev/null &
sleep 2

#!/usr/bin/env bash

shell_path=$(cd "$(dirname "$0")/../" && pwd)
PRODUCT_NAME=$(basename "$(dirname "${shell_path}")")
MODULE_NAME=$(basename "${shell_path}")
log_path="${DINGKAI_BASE}/logs/${PRODUCT_NAME}/${MODULE_NAME}"
mkdir -p "${log_path}"

# 按 hosts.host_name 的顺序查找当前主机，第一个命中的环境键作为 Spring Profile。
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

{{ if or (eq .JdkVersionNumber "17") (eq .JdkVersionNumber "21") }}
required_java_version={{.JdkVersionNumber}}
java_version=$(java -version 2>&1 | awk -F '"' '/version/ {print $2}')
if [[ "${java_version}" == 1.* ]]; then
    major_version=$(echo "${java_version}" | cut -d '.' -f 2)
else
    major_version=$(echo "${java_version}" | cut -d '.' -f 1)
fi

if [[ "${major_version}" -ge "${required_java_version}" ]]; then
    echo "当前Java版本为 ${java_version}，满足大于等于JDK ${required_java_version}的要求"
    export JAVA=java
else
    echo "当前Java版本为 ${java_version}，不满足大于等于JDK ${required_java_version}的要求"
    export JAVA_HOME="${DINGKAI_BASE}/program/${PRODUCT_NAME}/azul{{.JdkVersionNumber}}"
    if [ ! -f "${JAVA_HOME}/bin/java" ]; then
        echo "未找到随包 JDK{{.JdkVersionNumber}}: ${JAVA_HOME}/bin/java" >&2
        exit 1
    fi
    chmod +x "${JAVA_HOME}/bin/java"
    export JAVA="${JAVA_HOME}/bin/java"
fi
{{ else }}
export JAVA="${JAVA:-java}"
{{ end }}

nohup bash -x "${shell_path}/bin/start_web.sh" "${log_path}" >>"${log_path}/start.out" 2>>"${log_path}/start.err" </dev/null &
sleep 2

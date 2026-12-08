#!/usr/bin/env bash
set -euo pipefail

shell_path=$(cd "$(dirname "$0")/../" && pwd)
PRODUCT_NAME=$(basename "$(dirname "${shell_path}")")
MODULE_NAME=$(basename "${shell_path}")
log_path="${DINGKAI_BASE}/logs/${PRODUCT_NAME}/${MODULE_NAME}"
mkdir -p "${log_path}"
export LOG_PATH="${log_path}"

config_file="${DINGKAI_BASE}/program/${PRODUCT_NAME}/construction_blueprint/blueprint_2_1/config.yaml"
if [ ! -f "${config_file}" ]; then
    echo "cannot detect env: config file not found: ${config_file}" >&2
    exit 1
fi

hosts_type=$(awk '
    /^[[:space:]]*#/ { next }
    /^hosts:/ { in_hosts = 1; next }
    in_hosts && /^[^[:space:]#]/ { exit }
    in_hosts && /^  type:[[:space:]]+/ {
        line = $0
        sub(/^  type:[[:space:]]*/, "", line)
        print line
        exit
    }
' "${config_file}")

activite_profile=
case "${hosts_type}" in
    local)
        activite_profile=local
        ;;
    default|re)
        host_short=$(hostname -s)
        host_fqdn=$(hostname -f 2>/dev/null || hostname)
        activite_profile=$(awk -v hshort="${host_short}" -v hfqdn="${host_fqdn}" -v host_type="${hosts_type}" '
            /^[[:space:]]*#/ { next }
            /^hosts:/ { in_hosts = 1; next }
            in_hosts && /^[^[:space:]#]/ { exit }
            in_hosts && /^  type:[[:space:]]+/ { next }
            in_hosts && /^  host_name:/ { in_hn = 1; next }
            in_hn && /^    [^[:space:]]/ {
                key = $0
                sub(/^[[:space:]]*/, "", key)
                sub(/:.*/, "", key)
                next
            }
            in_hn && /^      - / {
                item = $0
                sub(/^[[:space:]]*-[[:space:]]*/, "", item)
                if (host_type == "re") {
                    if (match(hfqdn, item)) {
                        print key
                        exit
                    }
                } else if (index(item, ".") > 0) {
                    if (hfqdn == item) {
                        print key
                        exit
                    }
                } else if (hshort == item) {
                    print key
                    exit
                }
            }
        ' "${config_file}" 2>/dev/null || true)
        ;;
esac

if [ -z "${activite_profile}" ]; then
    echo "WARN: cannot detect environment, fallback to prod" >&2
    activite_profile=prod
fi
export ACTIVITE_PROFILE="${activite_profile}"

java_command="${JAVA:-java}"
java_version=$("${java_command}" -version 2>&1 | awk -F '"' '/version/ {print $2}')
if [ -z "${java_version}" ]; then
    echo "cannot detect Java version" >&2
    exit 1
fi
if [[ "${java_version}" == 1.* ]]; then
    major_version=$(echo "${java_version}" | cut -d '.' -f 2)
else
    major_version=$(echo "${java_version}" | cut -d '.' -f 1)
fi

required_java_version={{.JdkVersionNumber}}
if [[ "${major_version}" -lt "${required_java_version}" ]]; then
    export JAVA_HOME="${DINGKAI_BASE}/program/${PRODUCT_NAME}/azul{{.JdkVersionNumber}}"
    if [ ! -f "${JAVA_HOME}/bin/java" ]; then
        echo "JDK ${required_java_version} is required, bundled JRE not found: ${JAVA_HOME}/bin/java" >&2
        exit 1
    fi
    chmod +x "${JAVA_HOME}/bin/java"
    export JAVA="${JAVA_HOME}/bin/java"
else
    export JAVA="${java_command}"
fi

nohup bash -x "${shell_path}/bin/start_web.sh" "${log_path}" \
    >>"${log_path}/start.out" 2>>"${log_path}/start.err" </dev/null &
sleep 2

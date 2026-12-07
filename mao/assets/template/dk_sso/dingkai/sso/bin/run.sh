#!/usr/bin/env bash
shell_path=$(cd $(dirname "$0")/../ && pwd)
# 产品组件名称，根绝实际写
PRODUCT_NAME=$(basename $(dirname "$shell_path"))
# 模块名，根绝实际写
MODULE_NAME=$(basename "$shell_path")

log_path=${DINGKAI_BASE}/logs/${PRODUCT_NAME}/${MODULE_NAME}



# 判断当前环境: 与 construction_blueprint/blueprint_2_1/declarative_desc/dk_product_component.py 一致,
# 读取同目录 config.yaml 的 hosts.host_name, 按 YAML 顺序遍历, 命中本机主机名的第一个环境即为当前环境,
# 环境键名直接作为 _PROFILE 传给 start_web.sh (--spring.profiles.active)
config_file=${DINGKAI_BASE}/program/${PRODUCT_NAME}/construction_blueprint/blueprint_2_1/config.yaml
host_short=$(hostname -s)
host_fqdn=$(hostname -f)
if [ ! -f "${config_file}" ]; then
    echo "cannot detect env: config file not found: ${config_file}" >&2
    exit 1
fi
# 单个 awk 完成判断: 按 YAML 顺序遍历 hosts.host_name, 命中本机主机名的第一个环境键即当前环境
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
    echo "WARN: cannot detect env for host ${host_fqdn}, not found in hosts.host_name of ${config_file}; fallback to ACTIVITE_PROFILE=prod" >&2
    activite_profile=prod
fi
export ACTIVITE_PROFILE=${activite_profile}

# 获取Java版本信息
java_version=$(java -version 2>&1 | awk -F '"' '/version/ {print $2}')

# 提取主版本号
# 处理不同格式，如1.8.0_301、17.0.1、11.0.12等
if [[ $java_version == 1.* ]]; then
    # 处理1.x格式
    major_version=$(echo "$java_version" | cut -d '.' -f 2)
else
    # 处理10+格式
    major_version=$(echo "$java_version" | cut -d '.' -f 1)
fi

# 比较版本号
if [[ $major_version -ge 17 ]]; then
    echo "当前Java版本为 $java_version，满足大于等于JDK 17的要求"
    export JAVA="java"
else
    echo "当前Java版本为 $java_version，不满足大于等于JDK 17的要求"
    # 设置jdk17环境变量如果报错请手动修改
    export JAVA_HOME=${DINGKAI_BASE}/program/${PRODUCT_NAME}/azul17
    chmod +x -R $JAVA_HOME
    export JAVA="${JAVA_HOME}/bin/java"
fi


nohup sh -x "${shell_path}"/bin/start_web.sh "${log_path}" >>"${log_path}"/service.out 2>>"${log_path}"/service.err </dev/null &
# sleep一下 避免某些场景后台进程退出
sleep 2

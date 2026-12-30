#!/usr/bin/env bash

BASEDIR=$(cd "$(dirname "$0")/../" && pwd)
LOG_DIR="${1:-}"
if [ -z "${LOG_DIR}" ]; then
    PRODUCT_NAME=$(basename "$(dirname "${BASEDIR}")")
    MODULE_NAME=$(basename "${BASEDIR}")
    LOG_DIR="${DINGKAI_BASE}/logs/${PRODUCT_NAME}/${MODULE_NAME}"
fi

# run.sh 根据当前主机在 config.yaml 中匹配到的环境键；找不到时回退 prod。
export PROFILE_ACTIVE="${ACTIVITE_PROFILE:-prod}"

# 定义应用名称作为进程关键字
APP_NAME="{{.ModuleName}}_server"
# 二进制文件路径
BIN_PATH="${BASEDIR}/server.exe"

cleanup_archived_logs() {
    local cutoff archive_file file_name file_day
    cutoff=$(date -d '14 days ago' '+%Y.%m.%d' 2>/dev/null) || return 0
    for archive_file in "${LOG_DIR}"/app.????.??.??.log; do
        [ -f "${archive_file}" ] || continue
        file_name=$(basename "${archive_file}")
        if [[ "${file_name}" =~ ^app\.([0-9]{4}\.[0-9]{2}\.[0-9]{2})\.log$ ]]; then
            file_day="${BASH_REMATCH[1]}"
            if [[ "${file_day}" < "${cutoff}" ]]; then
                rm -f "${archive_file}"
            fi
        fi
    done
}

log_launcher_error() {
    local message="$1"
    local log_file="${LOG_DIR}/app.log"
    local today file_day archive_file
    mkdir -p "${LOG_DIR}" || return 1

    # start_web 可能在跨天后的首次启动中失败。先把前一日的 app.log 归档，
    # 使本次启动器错误仍写入当天的 app.log，而不是混入旧日志。
    if [ -f "${log_file}" ]; then
        today=$(date '+%Y.%m.%d')
        file_day=$(date -r "${log_file}" '+%Y.%m.%d' 2>/dev/null || true)
        if [ -n "${file_day}" ] && [ "${file_day}" != "${today}" ]; then
            archive_file="${LOG_DIR}/app.${file_day}.log"
            if [ -e "${archive_file}" ]; then
                cat "${log_file}" >> "${archive_file}" && : > "${log_file}"
            else
                mv "${log_file}" "${archive_file}"
            fi
        fi
    fi
    printf '%s [start_web] %s\n' "$(date '+%Y-%m-%d %H:%M:%S')" "${message}" >> "${log_file}" || return 1
    cleanup_archived_logs
}

# 以下错误发生时 Go 进程尚未启动，只能由启动器写入 app.log。
# 检查二进制文件是否存在
if [ ! -f "$BIN_PATH" ]; then
    log_launcher_error "ERROR binary file does not exist: ${BIN_PATH}"
    echo "错误：二进制文件 $BIN_PATH 不存在" >&2
    exit 1
fi
if [ ! -x "$BIN_PATH" ]; then
    log_launcher_error "ERROR binary file is not executable: ${BIN_PATH}"
    echo "错误：二进制文件 $BIN_PATH 不可执行" >&2
    exit 1
fi

# 配置位于模块目录下的 conf/，统一从模块目录启动。
cd "${BASEDIR}"

# 成功启动后的 stdout/stderr 不再写入文件，运行日志只由 server.exe 写入 app.log。
exec "$BIN_PATH" -app="$APP_NAME" APP_KEYWORD="$APP_NAME" >/dev/null 2>&1
status=$?
log_launcher_error "ERROR failed to execute binary: ${BIN_PATH}, status=${status}"
exit "${status}"

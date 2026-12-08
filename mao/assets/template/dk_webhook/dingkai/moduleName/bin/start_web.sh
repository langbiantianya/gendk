#!/usr/bin/env bash
set -euo pipefail

WEB_JVM_MEMORY="${WEB_JVM_MEMORY:-1024}"
JAVA="${JAVA:-java}"
SPRING_OPTIONS=("--spring.profiles.active=${ACTIVITE_PROFILE:-prod}")

BASEDIR=$(cd "$(dirname "$0")/../" && pwd)
MODULE_NAME=$(basename "${BASEDIR}")
LOG_PATH="."
if [ $# -ge 1 ]; then
    LOG_PATH=$1
fi

JAVA_OPTIONS=("-D${MODULE_NAME}_server")
LOG_OPTIONS=(
    -Dsdd.root.logger=INFO,DRFA
    -Dsdd.custom.logger=INFO,DRFA
    "-Dsdd.log.dir=${LOG_PATH}"
    -Dsdd.log.file=service.log
)
HEAP_OPTIONS=(
    "-Xms${WEB_JVM_MEMORY}m"
    "-Xmx${WEB_JVM_MEMORY}m"
)
THREAD_OPTIONS=(-Xss512k)
METASPACE_OPTIONS=(-XX:MetaspaceSize=128m -XX:MaxMetaspaceSize=256m)
GC_OPTIONS=(
    -XX:+UseG1GC
    -XX:MaxGCPauseMillis=100
    -XX:+UseStringDeduplication
    -XX:+ParallelRefProcEnabled
)

exec "${JAVA}" \
    "${JAVA_OPTIONS[@]}" \
    "${LOG_OPTIONS[@]}" \
    "${HEAP_OPTIONS[@]}" \
    "${THREAD_OPTIONS[@]}" \
    "${METASPACE_OPTIONS[@]}" \
    "${GC_OPTIONS[@]}" \
    -XX:OnOutOfMemoryError="kill -9 %p" \
    -jar "${BASEDIR}/server.jar" \
    "${SPRING_OPTIONS[@]}"

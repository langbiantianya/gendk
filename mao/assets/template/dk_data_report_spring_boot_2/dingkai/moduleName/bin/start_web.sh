#!/usr/bin/env bash

WEB_JVM_MEMORY="${WEB_JVM_MEMORY:-512}"
JAVA="${JAVA:-java}"
SPRING_OPTIONS=("--spring.profiles.active=${ACTIVITE_PROFILE:-prod}")
HEAP_OPTIONS=("-Xms${WEB_JVM_MEMORY}m" "-Xmx${WEB_JVM_MEMORY}m" "-XX:OnOutOfMemoryError=kill -9 %p")
BASEDIR=$(cd "$(dirname "$0")/../" && pwd)
MODULE_NAME=$(basename "${BASEDIR}")

LOG_PATH="."
if [ $# -ge 1 ]; then
    LOG_PATH=$1
fi

LOG_OPTIONS=(
    -Dsdd.root.logger=INFO,DRFA
    -Dsdd.custom.logger=INFO,DRFA
    "-Dsdd.log.dir=${LOG_PATH}"
    -Dsdd.log.file=service.log
)
JAVA_OPTIONS=("-D${MODULE_NAME}_server")

exec "$JAVA" "${JAVA_OPTIONS[@]}" "${LOG_OPTIONS[@]}" "${HEAP_OPTIONS[@]}" -jar "${BASEDIR}/server.jar" "${SPRING_OPTIONS[@]}"

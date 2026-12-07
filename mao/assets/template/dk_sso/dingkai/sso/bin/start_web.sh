#!/usr/bin/env bash

export WEB_JVM_MEMORY=512
JAVA="${JAVA:-java}"
LOG_PATH="."
if [ $# -ge 1 ]; then
    LOG_PATH=$1
fi

#!/bin/sh

SPRING_OPTIONS=("--spring.profiles.active=${ACTIVITE_PROFILE} ")
HEAP_OPTIONS=("-Xms${WEB_JVM_MEMORY}m" "-Xmx${WEB_JVM_MEMORY}m"  -XX:OnOutOfMemoryError="kill -9 %p")
BASEDIR=$(cd $(dirname "$0")/../ && pwd)

LOG_OPTIONS=(-Dsdd.root.logger=INFO,DRFA -Dsdd.custom.logger=INFO,DRFA "-Dsdd.log.dir=${LOG_PATH}" -Dsdd.log.file=sso.log)

JAVA_OPTIONS=(-Dsso_server)

exec $JAVA "${JAVA_OPTIONS[@]}" "${LOG_OPTIONS[@]}" "${HEAP_OPTIONS[@]}" -jar "${BASEDIR}/sso.jar" "${SPRING_OPTIONS[@]}"
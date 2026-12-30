#!/bin/sh
set -eu

MODULE_NAME="{{.ModuleName}}"
OUTPUT_DIR="output"
OUTPUT_TAR="${OUTPUT_DIR}/${MODULE_NAME}.tar.gz"
BUILD_DIR=$(mktemp -d)
PACKAGE_DIR="${BUILD_DIR}/package"

cleanup() {
    rm -rf "${BUILD_DIR}"
}
trap cleanup EXIT HUP INT TERM

mkdir -p "${OUTPUT_DIR}" "${PACKAGE_DIR}/${MODULE_NAME}/conf"
cp -R dingkai/. "${PACKAGE_DIR}/"

go mod tidy
CGO_ENABLED=0 go build -o "${PACKAGE_DIR}/${MODULE_NAME}/server.exe" .
cp -R conf/. "${PACKAGE_DIR}/${MODULE_NAME}/conf/"

tar -czf "${OUTPUT_TAR}" -C "${PACKAGE_DIR}" .

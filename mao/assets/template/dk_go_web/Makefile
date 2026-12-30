MODULE_NAME := {{.ModuleName}}
BUILD_ROOT := build
PACKAGE_DIR := $(BUILD_ROOT)/package
OUTPUT_TAR := output/$(MODULE_NAME).tar.gz

.PHONY: build run test clean

build:
	rm -rf $(PACKAGE_DIR)
	mkdir -p output $(PACKAGE_DIR)/$(MODULE_NAME)/conf
	cp -R dingkai/. $(PACKAGE_DIR)/
	go mod tidy
	CGO_ENABLED=0 go build -o $(PACKAGE_DIR)/$(MODULE_NAME)/server.exe .
	cp -R conf/. $(PACKAGE_DIR)/$(MODULE_NAME)/conf/
	tar -czf $(OUTPUT_TAR) -C $(PACKAGE_DIR) .
	rm -rf $(BUILD_ROOT)
	@printf 'Packaged: %s\n' "$(OUTPUT_TAR)"

run:
	go run .

test:
	CGO_ENABLED=0 go test ./...

clean:
	rm -rf build output

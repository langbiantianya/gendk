# {{.ProjectName}}

## 本地开发

```shell
make run
make test
make build
```

`make build` 最终生成 `output/{{.ModuleName}}.tar.gz`，可通过 `make clean` 清理构建产物。

## 部署

### 首次

```shell
dingkai install -p {{.ProjectName}} -f {{.ModuleName}}.tar.gz --default
```

### 更新

```shell
dingkai install -p {{.ProjectName}} -f {{.ModuleName}}.tar.gz --default --reinstall
```

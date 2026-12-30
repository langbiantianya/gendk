# {{.ProjectName}}

## 日志

部署到 `${DINGKAI_BASE}/program/<产品>/<模块>/` 后，应用日志写入
`${DINGKAI_BASE}/logs/<产品>/<模块>/app.log`。日期变化时将前一天的日志归档为
`app.yyyy.MM.DD.log`，默认保留最近 15 天（含当天），可通过 `[log_rotation]` 的
`retention_days` 调整。本地直接运行时日志仅输出到控制台。

## 部署

### 首次

```shell
dingkai install -p {{.ProjectName}} -f {{.ModuleName}}.tar.gz --default
```

### 更新

```shell
dingkai install -p {{.ProjectName}} -f {{.ModuleName}}.tar.gz --default --reinstall
```

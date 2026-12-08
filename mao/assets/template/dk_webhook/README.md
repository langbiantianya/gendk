# {{.ProjectName}}

定开 Webhook 项目模板，包含 Spring Boot 3/4 应用、通用 Webhook 接入模块、nginx 蓝图
和 JDK 17/21 随包构建能力。Spring Boot 3 使用 JDK 17；Spring Boot 4 可选择 JDK 17
或 JDK 21。

## 接入 Webhook

业务处理入口为：

```text
app/src/main/java/com/sensorsdata/processor/WebhookProcessor.java
```

模板默认只记录事件并返回成功。接入业务时请在该类中完成数据处理，并为每个事件调用
`response.succeeded()` 或 `response.failed(reason)`。

默认 Servlet 映射为 `http://127.0.0.1:{{.ServerPort}}/{{.ModuleName}}/*`，nginx 对外
入口为 `/api/{{.ModuleName}}/webhook`。

签名校验 token 通过 `WEBHOOK_SECRET_TOKEN` 环境变量注入：

```shell
export WEBHOOK_SECRET_TOKEN=your-token
```

留空时不校验签名，仅建议本地调试使用。

## 多环境

蓝图 `config.yaml` 默认使用 `type: local`，启动脚本会激活 `local` Profile。需要按主机
选择环境时，可将配置改为：

<!-- prettier-ignore -->
```yaml
hosts:
  type: default
  port: {{.ServerPort}}
  host_name:
    local:
      - dev-host-1
    poc:
      - poc-host-1
    prod:
      - prod-host-1
```

环境名称可以自由定义，启动脚本会将命中的环境名称传给
`--spring.profiles.active`。对应配置放入 `resources/application-<环境名称>.yaml`。

## 本地运行

```shell
./gradlew :app:bootRun --args='--spring.profiles.active=local'
```

## 定开构建

```shell
./gradlew :app:打包
```

构建产物位于 `output/{{.ModuleName}}.tar.gz`，同时会下载所选版本的 JRE 到
`dingkai/azul{{.JdkVersionNumber}}`。

## 部署

首次部署：

```shell
dingkai install -p {{.ProjectName}} -f {{.ModuleName}}.tar.gz --default
```

更新部署：

```shell
dingkai install -p {{.ProjectName}} -f {{.ModuleName}}.tar.gz --default --reinstall
```

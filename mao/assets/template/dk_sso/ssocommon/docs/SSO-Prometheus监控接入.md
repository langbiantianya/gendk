# SSO Prometheus 监控接入

## 1. 背景

`dk_sso` 是常驻 Spring Boot 4.2 Web 服务。平台固定规则
`SddSsoBizExceptionAlert` 只要求 `sdd_sso_biz_exception_count_total`。

本实现参考已跑通的雅迪 SSO 项目，采用 Micrometer 主动推送 Pushgateway；同时保留
SSO 扩展错误、身份提供商上游耗时与状态、HTTP、JVM、进程和 Tomcat 指标。

Pushgateway 可能运行在集群任意节点，因此程序每 15 秒重新读取 `/etc/hosts`，对文件中的
每个节点尝试推送。推送成功返回 2xx 的节点都会收到指标；超时或连接失败的节点会被跳过，
下一轮自动重试。

## 2. 上报链路

```text
dk_sso (Micrometer + /etc/hosts)
  -> 所有可用的 Pushgateway:8315
  -> Prometheus
  -> Thanos Ruler / Alertmanager / 烽燧
  -> Grafana
```

Pushgateway 分组：

```text
job=dk_sso
product_component=sdd
dingkai_product_component=dk_sso
module=sso
module_role=sso
instance=<host>:<port>
```

推送频率 15 秒，程序停机时不会删除 Pushgateway 分组。

## 3. 指标

### 3.1 平台指标

| 指标 | 类型 | 说明 |
|---|---|---|
| `sdd_sso_biz_exception_count_total` | Counter | 单点登录业务异常累计次数 |

业务标签只有低基数的 `source`。`source` 与扩展指标的 `error_type` 使用相同值：

- `verifier_error`
- `username_missing`
- `platform_login_api_error`
- `project_access_denied`
- `redirect_uri_invalid`
- `after_login_hook_error`
- `compatibility_code_error`
- `platform_password_error`
- `password_login_disabled`
- `sso_userinfo_invalid_request`
- `oauth_token_invalid_grant`
- `login_unexpected_error`
- `authorize_fail`

不得把用户名、邮箱、token、项目名或 URL 放入标签。

### 3.2 扩展指标

| 指标 | 类型 | 主要标签 |
|---|---|---|
| `dingkai_sso_error_total` | Counter | `application`、`flow`、`error_type` |
| `dingkai_sso_upstream_duration_seconds` | Histogram | `application`、`upstream` |
| `dingkai_sso_upstream_status_total` | Counter | `application`、`upstream`、`http_status` |
| `http_server_requests_seconds` | Histogram | Spring MVC 自动标签 |
| `jvm_*` / `process_cpu_usage` / `tomcat_threads_busy_threads` | 自动 | Micrometer 自动采集 |

`application=dk_sso`。`flow` 使用 `authorize`、`callback`、`token`、`userinfo`；
`upstream` 使用 `token`、`userinfo`、`idp_callback`。

## 4. 多节点推送配置

Spring Boot 内置 Pushgateway exporter 只支持单地址，因此已关闭，改由 `ssocommon` 中的
`MultiNodePushgatewayExporter` 负责多节点推送：

```yaml
management:
  prometheus:
    metrics:
      export:
        enabled: true
        pushgateway:
          enabled: false

sensors:
  metrics:
    pushgateway:
      hosts-file: "${PUSHGATEWAY_HOSTS_FILE:/etc/hosts}"
      port: 8315
      scheme: "${PUSHGATEWAY_SCHEME:http}"
      job: dk_sso
      push-rate: 15s
      connect-timeout: 2s
      read-timeout: 5s
      grouping-key:
        product_component: sdd
        dingkai_product_component: dk_sso
        module: sso
        module_role: sso
        instance: "${HOSTNAME:localhost}:${server.port}"
```

`/etc/hosts` 按标准格式读取，每行只把第一个字段作为节点地址，忽略注释和别名。例如：

```text
10.0.0.11 pushgateway-01.example pushgateway-01
10.0.0.12 pushgateway-02.example pushgateway-02
10.0.0.13 pushgateway-03.example pushgateway-03
```

生产环境默认开启推送，可通过 `SEND_METRICS=false` 关闭。hosts 文件路径可通过
`PUSHGATEWAY_HOSTS_FILE` 覆盖。程序启动后立即推送一次，之后每 15 秒推送一次；每个节点
的推送结果就是该节点本轮是否可用的判断依据，不需要额外健康检查请求。

依赖：

```text
io.micrometer:micrometer-registry-prometheus
io.prometheus:prometheus-metrics-exporter-pushgateway
```

## 5. 告警

平台固定规则直接复用：

```promql
sum by (customer_id, environment, product_component, module, module_role)
  (increase(sdd_sso_biz_exception_count_total{product_component="sdd"}[30m])) > 5
```

`customer_id` 和 `environment` 由 Prometheus 外部标签提供。项目只补充平台没有的
推送停滞和无数据告警，见
`src/main/resources/monitoring/rules/dk-sso.rules.yml`。

## 6. 看板

看板文件：`src/main/resources/monitoring/grafana/dk-sso-overview.json`。

包含业务异常总量与分类、Pushgateway 推送新鲜度、上游接口 P95 和实例数量。
变量至少包括 `datasource` 和 `instance`。

## 7. 自测

运行完整测试：

```bash
bash gradlew :ssocommon:test :app:test --no-daemon
```

测试覆盖：

- Counter 导出名为 `sdd_sso_biz_exception_count_total`，没有 `_total_total`；
- Prometheus 文本包含 `# TYPE` 和结尾换行；
- `/etc/hosts` 格式、注释、别名和重复节点解析正确；
- 多节点配置、固定端口 `8315` 和分组键可以正确绑定；
- 同时存在可用/不可用节点时，只向可用节点推送，失败节点不影响其他节点；
- 平台指标与扩展错误指标同步增长；
- 上游耗时直方图和 HTTP 状态计数正常。

安装到测试环境后执行真实链路验收：

```bash
awk '!/^[[:space:]]*#/ && NF { print $1 }' /etc/hosts \
  | sort -u \
  | while read -r node; do
      curl -fsS "http://${node}:8315/metrics" \
        | grep sdd_sso_biz_exception_count_total
    done

curl -fsSG "${PROMETHEUS_URL}/api/v1/query" \
  --data-urlencode 'query=count by (job, instance, module, module_role) (sdd_sso_biz_exception_count_total{product_component="sdd"})'
```

制造一次失败后查询：

```bash
curl -fsSG "${PROMETHEUS_URL}/api/v1/query" \
  --data-urlencode 'query=sum by (source) (increase(sdd_sso_biz_exception_count_total{product_component="sdd"}[30m]))'
```

测试分组用完后：

```bash
awk '!/^[[:space:]]*#/ && NF { print $1 }' /etc/hosts \
  | sort -u \
  | while read -r node; do
      curl -X DELETE \
        "http://${node}:8315/metrics/job/dk_sso/product_component/sdd/module/sso/module_role/sso/instance/<host>:<port>"
    done
```

## 8. 边界

- 指标异常会被指标门面吞掉，不能影响登录。
- `source`、`flow`、`error_type`、`upstream` 都是低基数枚举。
- 非 HTTP 上游异常的 `http_status` 记为 `0`。
- 计数器采用懒注册，第一次产生对应事件后才出现序列。
- 多节点推送按 hosts 文件顺序串行执行；单节点连接超时 2 秒、读取超时 5 秒。
- 集群新增 Pushgateway 节点后，只要 `/etc/hosts` 更新，下一轮推送会自动识别。
- 当前本地环境无法访问真实 Pushgateway/Prometheus，远端链路需在测试环境验收。

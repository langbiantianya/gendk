# ssocommon

This module vendors `com.sensorsdata.analytics.sso:ssocommon:2.1.2`, the latest
version published in the private Maven repository.

The private repository does not publish a `-sources.jar` for this release. The
Java sources were reconstructed from the published `2.1.2` class artifact with
CFR 0.152 and adapted to the application's Spring Boot 4.2 runtime:

- Jakarta Servlet API
- Jackson 3
- Spring Framework 7 `RestClient`

The main application consumes this module through `project(":ssocommon")`.

## Monitoring

The module owns the reusable SSO monitoring integration:

- `SsoBizMetrics` exposes the platform and extended SSO metrics.
- `MultiNodePushgatewayExporter` reads `/etc/hosts` and pushes to every reachable
  Pushgateway on port `8315`.
- `application-ssocommon.yml` contains the shared Micrometer and multi-node push defaults.
- `monitoring/rules/dk-sso.rules.yml` contains push staleness alerts.
- `monitoring/grafana/dk-sso-overview.json` contains the Grafana dashboard.

Applications import the shared configuration from `application.yml`:

```yaml
spring:
  config:
    import: classpath:application-ssocommon.yml
```

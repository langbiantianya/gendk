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

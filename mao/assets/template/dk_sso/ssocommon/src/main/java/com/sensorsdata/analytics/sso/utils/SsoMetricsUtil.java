package com.sensorsdata.analytics.sso.utils;

import com.sensorsdata.framework.common.metric.PrometheusExporter;
import io.prometheus.client.Counter;
import lombok.experimental.UtilityClass;

@UtilityClass
public final class SsoMetricsUtil {
    private static String moduleName;
    private static final Counter SDD_SSO_BIZ_EXCEPTION_COUNT_TOTAL;

    public static void init(String product, String module) throws Exception {
        PrometheusExporter.builder().jobName(product + "-" + module).build();
        moduleName = module;
        ((Counter.Child)SDD_SSO_BIZ_EXCEPTION_COUNT_TOTAL.labels(new String[]{moduleName, "500"})).inc(0.0);
    }

    public static void sendSso() {
        ((Counter.Child)SDD_SSO_BIZ_EXCEPTION_COUNT_TOTAL.labels(new String[]{moduleName, "500"})).inc(1.0);
    }
    static {
        SDD_SSO_BIZ_EXCEPTION_COUNT_TOTAL = (Counter)((Counter.Builder)((Counter.Builder)((Counter.Builder)Counter.build().name("sdd_sso_biz_exception_count_total")).help("sso alert desc")).labelNames(new String[]{"module_role", "fail_reason"})).register();
    }
}

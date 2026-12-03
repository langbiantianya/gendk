package com.sensorsdata.analytics.sso.service.impl;

import com.sensorsdata.analytics.sso.config.JobConfig;
import com.sensorsdata.analytics.sso.metrics.SsoBizMetrics;
import com.sensorsdata.analytics.sso.service.SendMetricsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@RequiredArgsConstructor
public class SendMetricsServiceImp
implements SendMetricsService {
    private final JobConfig jobConfig;
    private final SsoBizMetrics bizMetrics;

    @Override
    public void send(String flow, String errorType) {
        if (this.jobConfig.isSendMetrics()) {
            log.info("record SSO metrics, flow={}, errorType={}", flow, errorType);
            try {
                bizMetrics.error(flow, errorType);
            }
            catch (Exception e) {
                log.error("send metrics failed!", (Throwable)e);
            }
        } else {
            log.warn("not send prometheus metrics !, please set conf sensors.conf.send_metrics: true");
        }
    }
}

package com.sensorsdata.analytics.sso.service.impl;

import com.sensorsdata.analytics.sso.config.JobConfig;
import com.sensorsdata.analytics.sso.service.SendMetricsService;
import com.sensorsdata.analytics.sso.utils.SsoMetricsUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@RequiredArgsConstructor
public class SendMetricsServiceImp
implements SendMetricsService {
    private final JobConfig jobConfig;

    @Override
    public void send() {
        if (this.jobConfig.isSendMetrics()) {
            log.info("send metrics to prometheus !!");
            try {
                SsoMetricsUtil.sendSso();
            }
            catch (Exception e) {
                log.error("send metrics failed!", (Throwable)e);
            }
        } else {
            log.warn("not send prometheus metrics !, please set conf sensors.conf.send_metrics: true");
        }
    }
}

package com.sensorsdata.analytics.sso.context;

import com.sensorsdata.analytics.sso.config.JobConfig;
import com.sensorsdata.analytics.sso.utils.SsoMetricsUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextRefreshedEvent;

@Slf4j
public class ApplicationStartListener
implements ApplicationListener<ContextRefreshedEvent> {
    public void onApplicationEvent(ContextRefreshedEvent event) {
        block5: {
            JobConfig jobConfig = (JobConfig)event.getApplicationContext().getBean(JobConfig.class);
            if (jobConfig.isSendMetrics()) {
                log.info("init prometheus metrics!");
                try {
                    SsoMetricsUtil.init(jobConfig.getProduct(), jobConfig.getModule());
                    break block5;
                }
                catch (Exception e) {
                    log.error("init prometheus metrics failed!!, If the environment is idea, set conf sensors.conf.send_metrics: false");
                    throw new IllegalStateException("init prometheus metrics failed", e);
                }
            }
            log.warn("dont init prometheus metrics!, please set conf sensors.conf.send_metrics: true");
        }
    }
}

package com.sensorsdata.conf;

import com.sensorsdata.webhook.middleman.SfWebhookAsyncMiddleManServlet;
import com.sensorsdata.webhook.middleman.SfWebhookMiddleManProcessor;
import com.sensorsdata.webhook.processor.SfWebhookProcessor;
import com.sensorsdata.webhook.processor.SfWebhookServlet;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.util.Map;

@Configuration
public class EndpointServerAutoConfigure {
    private final ApplicationContext applicationContext;
    private final WebhookProperties webhookProperties;

    public EndpointServerAutoConfigure(
            ApplicationContext applicationContext,
            WebhookProperties webhookProperties
    ) {
        this.applicationContext = applicationContext;
        this.webhookProperties = webhookProperties;
    }

    @Bean
    public ServletRegistrationBean<?> webhookServletRegistration() {
        Map<String, SfWebhookMiddleManProcessor> middleManProcessorMap =
                applicationContext.getBeansOfType(SfWebhookMiddleManProcessor.class);
        Map<String, SfWebhookProcessor> processorMap =
                applicationContext.getBeansOfType(SfWebhookProcessor.class);

        if (middleManProcessorMap.isEmpty() && processorMap.isEmpty()) {
            throw new IllegalArgumentException("请实现 SfWebhookProcessor 或 SfWebhookMiddleManProcessor");
        }
        if (!middleManProcessorMap.isEmpty() && !processorMap.isEmpty()) {
            throw new IllegalArgumentException("SfWebhookProcessor 与 SfWebhookMiddleManProcessor 只能注册一种");
        }
        if (middleManProcessorMap.size() > 1) {
            throw new IllegalArgumentException("只能注册一个 SfWebhookMiddleManProcessor 实现");
        }
        if (processorMap.size() > 1) {
            throw new IllegalArgumentException("只能注册一个 SfWebhookProcessor 实现");
        }

        byte[] secretTokenBytes = null;
        if (StringUtils.hasText(webhookProperties.getSecretToken())) {
            secretTokenBytes = webhookProperties.getSecretToken().getBytes(StandardCharsets.UTF_8);
        }

        String[] urlMappings = webhookProperties.getServer().getUrlMappings();
        if (middleManProcessorMap.isEmpty()) {
            SfWebhookServlet servlet = new SfWebhookServlet(
                    processorMap.values().iterator().next(),
                    secretTokenBytes
            );
            return new ServletRegistrationBean<>(servlet, urlMappings);
        }

        SfWebhookAsyncMiddleManServlet servlet = new SfWebhookAsyncMiddleManServlet(
                middleManProcessorMap.values().iterator().next(),
                secretTokenBytes
        );
        return new ServletRegistrationBean<>(servlet, urlMappings);
    }
}

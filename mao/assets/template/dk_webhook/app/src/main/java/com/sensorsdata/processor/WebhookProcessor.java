package com.sensorsdata.processor;

import com.sensorsdata.webhook.entry.SfWebhookEntry;
import com.sensorsdata.webhook.processor.SfWebhookProcessor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 通用 Webhook 示例处理器。
 *
 * <p>接入业务时请替换或扩展本类，并在每个事件处理完成后调用
 * {@code response.succeeded()} 或 {@code response.failed(reason)}。
 */
@Component
@Slf4j
public class WebhookProcessor implements SfWebhookProcessor {

    @Override
    public void handleWebhookEntries(List<SfWebhookEntry> entries) {
        for (SfWebhookEntry entry : entries) {
            try {
                log.info(
                        "received webhook event, project={}, sendId={}",
                        entry.getRequest() == null ? null : entry.getRequest().getProjectName(),
                        entry.getRequest() == null ? null : entry.getRequest().getSendId()
                );
                entry.getResponse().succeeded();
            } catch (Exception exception) {
                String reason = exception.getMessage() == null ? "process webhook event failed" : exception.getMessage();
                entry.getResponse().failed(reason);
                log.error("process webhook event failed", exception);
            }
        }
    }
}

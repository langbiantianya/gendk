package com.sensorsdata.analytics.sso.service;

public interface SendMetricsService {
    void send(String flow, String errorType);

    default void send() {
        send("callback", "unknown");
    }
}

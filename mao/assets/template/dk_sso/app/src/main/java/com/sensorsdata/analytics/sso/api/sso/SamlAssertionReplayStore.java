package com.sensorsdata.analytics.sso.api.sso;

import com.hazelcast.core.HazelcastInstance;
import com.hazelcast.map.IMap;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * SAML2 断言防重放存储。
 *
 * <p>存在 Hazelcast 实例时使用分布式 Map，高可用部署下可以在不同节点共享
 * 断言消费状态；否则回退到当前进程内存储。</p>
 */
@Component
@Slf4j
public class SamlAssertionReplayStore {
    private static final String ASSERTION_PREFIX = "assertion:";

    private final ObjectProvider<HazelcastInstance> hazelcastInstanceProvider;
    private final ConcurrentMap<String, Long> localExpirations = new ConcurrentHashMap<>();
    private volatile IMap<String, Long> distributedExpirations;

    public SamlAssertionReplayStore(
            ObjectProvider<HazelcastInstance> hazelcastInstanceProvider) {
        this.hazelcastInstanceProvider = hazelcastInstanceProvider;
    }

    /**
     * 原子标记 SAML 断言 ID，避免同一个断言被重复消费。
     *
     * @return true 表示首次使用
     */
    public boolean markAssertionUsed(String assertionId, int ttlSeconds) {
        String key = ASSERTION_PREFIX + assertionId;
        long expiresAt = Instant.now()
                .plusSeconds(Math.max(1, ttlSeconds))
                .toEpochMilli();
        Long previous;
        IMap<String, Long> distributed = distributedExpirations();
        if (distributed != null) {
            previous = distributed.putIfAbsent(key, expiresAt);
        } else {
            previous = localExpirations.putIfAbsent(key, expiresAt);
        }
        if (previous == null) {
            log.info("SAML_REPLAY_MARKED assertionId={}, storage={}",
                    assertionId, distributed != null ? "hazelcast" : "local");
            return true;
        }
        if (previous <= System.currentTimeMillis()) {
            if (distributed != null) {
                distributed.remove(key, previous);
            } else {
                localExpirations.remove(key, previous);
            }
            return distributed != null
                    ? distributed.putIfAbsent(key, expiresAt) == null
                    : localExpirations.putIfAbsent(key, expiresAt) == null;
        }
        log.warn("SAML_REPLAY_REJECTED assertionId={}, storage={}",
                assertionId, distributed != null ? "hazelcast" : "local");
        return false;
    }

    private IMap<String, Long> distributedExpirations() {
        IMap<String, Long> current = distributedExpirations;
        if (current != null) {
            return current;
        }
        HazelcastInstance hazelcastInstance = hazelcastInstanceProvider.getIfAvailable();
        if (hazelcastInstance == null) {
            return null;
        }
        distributedExpirations = hazelcastInstance.getMap("saml-assertion-replay");
        return distributedExpirations;
    }
}

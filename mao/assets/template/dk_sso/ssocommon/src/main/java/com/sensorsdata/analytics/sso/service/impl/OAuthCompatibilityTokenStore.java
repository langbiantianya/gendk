package com.sensorsdata.analytics.sso.service.impl;

import com.hazelcast.core.HazelcastInstance;
import com.hazelcast.map.IMap;
import com.sensorsdata.analytics.sso.model.CheckTokenResult;
import java.io.Serializable;
import java.net.URI;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * 平台 OAuth 兼容链路使用的一次性 code 和短期 access token。
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class OAuthCompatibilityTokenStore {
    private static final String CODE_PREFIX = "code:";
    private static final String TOKEN_PREFIX = "token:";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final ObjectProvider<HazelcastInstance> hazelcastInstanceProvider;
    private final ConcurrentMap<String, StoredProfile> localStore = new ConcurrentHashMap<>();
    private volatile IMap<String, StoredProfile> distributedStore;

    public String issueCode(CheckTokenResult userInfo, int ttlSeconds) {
        String code = store(CODE_PREFIX, attributes(userInfo), ttlSeconds);
        log.info("SSO_COMPATIBILITY_CODE_CREATED ttlSeconds={}, storage={}",
                ttlSeconds, distributedStore != null ? "hazelcast" : "local");
        return code;
    }

    public Map<String, Object> exchangeCode(String code) {
        log.info("SSO_COMPATIBILITY_CODE_EXCHANGE_START");
        StoredProfile stored = remove(CODE_PREFIX + code);
        if (stored == null || stored.isExpired()) {
            log.warn("SSO_COMPATIBILITY_CODE_EXCHANGE_FAILED reason=invalid_or_expired");
            throw new IllegalArgumentException("authorization code is invalid or expired");
        }
        log.info("SSO_COMPATIBILITY_CODE_EXCHANGE_SUCCESS");
        return stored.attributes();
    }

    public String issueAccessToken(Map<String, Object> attributes, int ttlSeconds) {
        String token = store(TOKEN_PREFIX, attributes, ttlSeconds);
        log.info("SSO_COMPATIBILITY_ACCESS_TOKEN_CREATED ttlSeconds={}, storage={}",
                ttlSeconds, distributedStore != null ? "hazelcast" : "local");
        return token;
    }

    public Map<String, Object> findAccessToken(String accessToken) {
        log.info("SSO_COMPATIBILITY_ACCESS_TOKEN_LOOKUP");
        StoredProfile stored = get(TOKEN_PREFIX + accessToken);
        if (stored == null || stored.isExpired()) {
            log.warn("SSO_COMPATIBILITY_ACCESS_TOKEN_LOOKUP_MISS");
            return null;
        }
        log.info("SSO_COMPATIBILITY_ACCESS_TOKEN_LOOKUP_SUCCESS");
        return stored.attributes();
    }

    public ResponseEntity<String> appendCode(
            ResponseEntity<String> response, String code) {
        URI location = response.getHeaders().getLocation();
        if (location == null) {
            return response;
        }
        URI updatedLocation = URI.create(
                UriComponentsBuilder.fromUri(location)
                        .queryParam("code", code)
                        .build()
                        .toUriString());
        HttpHeaders headers = new HttpHeaders();
        headers.putAll(response.getHeaders());
        headers.setLocation(updatedLocation);
        log.info("SSO_COMPATIBILITY_CODE_APPENDED");
        return new ResponseEntity<>(response.getBody(), headers, response.getStatusCode());
    }

    private String store(String prefix, Map<String, Object> attributes, int ttlSeconds) {
        String value = randomValue();
        put(prefix + value, new StoredProfile(
                new LinkedHashMap<>(attributes),
                Instant.now().plusSeconds(Math.max(1, ttlSeconds)).toEpochMilli()));
        return value;
    }

    private StoredProfile get(String key) {
        IMap<String, StoredProfile> distributed = distributedStore();
        return distributed != null ? distributed.get(key) : localStore.get(key);
    }

    private void put(String key, StoredProfile profile) {
        IMap<String, StoredProfile> distributed = distributedStore();
        if (distributed != null) {
            distributed.put(key, profile);
        } else {
            localStore.put(key, profile);
        }
    }

    private StoredProfile remove(String key) {
        IMap<String, StoredProfile> distributed = distributedStore();
        return distributed != null ? distributed.remove(key) : localStore.remove(key);
    }

    private IMap<String, StoredProfile> distributedStore() {
        IMap<String, StoredProfile> current = distributedStore;
        if (current != null) {
            return current;
        }
        HazelcastInstance hazelcastInstance = hazelcastInstanceProvider.getIfAvailable();
        if (hazelcastInstance == null) {
            return null;
        }
        distributedStore = hazelcastInstance.getMap("oauth-compatibility-tokens");
        return distributedStore;
    }

    private static Map<String, Object> attributes(CheckTokenResult userInfo) {
        Map<String, Object> attributes = new LinkedHashMap<>();
        if (userInfo.getUserAttributes() != null) {
            attributes.putAll(userInfo.getUserAttributes());
        }
        putIfNotNull(attributes, "username", userInfo.getUsername());
        putIfNotNull(attributes, "preferred_username", userInfo.getUsername());
        putIfNotNull(attributes, "user_cname", userInfo.getUserCname());
        putIfNotNull(attributes, "role", userInfo.getRole());
        putIfNotNull(attributes, "project", userInfo.getProjectName());
        return attributes;
    }

    private static void putIfNotNull(
            Map<String, Object> attributes, String key, Object value) {
        if (value != null) {
            attributes.put(key, value);
        }
    }

    private static String randomValue() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public record StoredProfile(
            Map<String, Object> attributes,
            long expiresAt) implements Serializable {
        public boolean isExpired() {
            return expiresAt <= System.currentTimeMillis();
        }
    }
}

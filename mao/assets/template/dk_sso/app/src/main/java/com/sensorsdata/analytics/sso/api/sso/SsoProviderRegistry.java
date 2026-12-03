package com.sensorsdata.analytics.sso.api.sso;

import com.sensorsdata.analytics.sso.config.SsoConfig;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * 根据 sso.provider 和 sso.protocol 选择协议实现。
 */
@Component
public class SsoProviderRegistry {
    private final SsoConfig config;
    private final Map<ProviderKey, SsoProvider> providers = new HashMap<>();

    public SsoProviderRegistry(SsoConfig config, List<SsoProvider> providers) {
        this.config = config;
        providers.forEach(provider -> {
            ProviderKey key = new ProviderKey(provider.identityProvider(), provider.protocol());
            if (this.providers.put(key, provider) != null) {
                throw new IllegalStateException("duplicate SSO implementation: " + key);
            }
        });
    }

    public SsoProvider current() {
        SsoIdentityProvider identityProvider = config.getProvider() == null
                ? SsoIdentityProvider.MICROSOFT
                : config.getProvider();
        SsoProtocol protocol = config.getProtocol() == null
                ? SsoProtocol.OIDC
                : config.getProtocol();
        SsoProvider provider = providers.get(new ProviderKey(identityProvider, protocol));
        if (provider == null) {
            throw new IllegalStateException(
                    "unsupported SSO implementation: " + identityProvider + "/" + protocol);
        }
        return provider;
    }

    private record ProviderKey(
            SsoIdentityProvider identityProvider,
            SsoProtocol protocol) {
    }
}

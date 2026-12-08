/*
 * Copyright 2026 Sensors Data Co., Ltd
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.sensorsdata.webhook.server;

import lombok.experimental.UtilityClass;

import java.util.Iterator;
import java.util.ServiceLoader;

/**
 * 通过 Java SPI (ServiceLoader) 加载 {@link EndpointServer} 实例的工厂。
 * <p>
 * 使用方式：
 * <ul>
 *   <li>任何支持 Java SPI 的 DI 框架（Spring Boot、CDI、Guice 等）都可以自动发现
 *       {@code META-INF/services/com.sensorsdata.webhook.server.EndpointServer} 中注册的实现。</li>
 *   <li>非 DI 场景下，可直接调用 {@link #load()} 拿到默认实现。</li>
 * </ul>
 *
 * <p>注册自定义实现：在 classpath 中提供
 * {@code META-INF/services/com.sensorsdata.webhook.server.EndpointServer} 文件，
 * 内容为实现类的全限定名（每行一个）。</p>
 */
@UtilityClass
public class EndpointServerFactory {

    /**
     * 通过 {@link ServiceLoader} 加载第一个可用的 {@link EndpointServer} 实现。
     *
     * @return SPI 中注册的第一个实现
     * @throws IllegalStateException 如果未找到任何实现
     */
    public EndpointServer load() {
        ServiceLoader<EndpointServer> loader = ServiceLoader.load(EndpointServer.class);
        Iterator<EndpointServer> iterator = loader.iterator();
        if (!iterator.hasNext()) {
            throw new IllegalStateException(
                    "No EndpointServer implementation found via SPI. "
                            + "Please provide one in META-INF/services/" + EndpointServer.class.getName());
        }
        return iterator.next();
    }

    /**
     * 通过 {@link ServiceLoader} 加载所有可用的 {@link EndpointServer} 实现，按注册顺序返回。
     *
     * @return SPI 中注册的所有实现
     */
    public java.util.List<EndpointServer> loadAll() {
        return ServiceLoader.load(EndpointServer.class).stream()
                .map(ServiceLoader.Provider::get)
                .collect(java.util.stream.Collectors.toList());
    }
}
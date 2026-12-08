/*
 * Copyright 2019 Sensors Data Co., Ltd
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

import jakarta.servlet.http.HttpServlet;

/**
 * Webhook 服务的接口定义
 * <p>
 * 用于启动、停止和等待一个本地 HTTP 服务，监听来自神策服务器的 webhook 请求。
 * 通过不同的实现，可以接入不同的 Servlet 容器。
 */
public interface EndpointServer {

    /**
     * 启动服务，使用默认路径：/
     *
     * @param localPort         本地监听端口
     * @param servlet           用于处理 webhook 请求的 servlet
     * @param threadPoolMaxSize 线程池最大大小
     */
    default void startServer(int localPort, HttpServlet servlet, int threadPoolMaxSize) throws Exception {
        // 默认映射路径
        startServer(localPort, "/", servlet, threadPoolMaxSize);
    }

    /**
     * 启动服务，自定义servlet访问路径
     *
     * @param localPort         本地监听端口
     * @param servletPath       servlet访问路径，例如 /
     * @param servlet           用于处理 webhook 请求的 servlet
     * @param threadPoolMaxSize 线程池最大大小
     */
    void startServer(int localPort, String servletPath, HttpServlet servlet, int threadPoolMaxSize) throws Exception;


    void stop() throws Exception;

    void join() throws InterruptedException;
}

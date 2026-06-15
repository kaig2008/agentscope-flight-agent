/*
 * Copyright 2024-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 */
package io.agentscope.examples.flight.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Flight Agent 的配置项，绑定 {@code flight-agent.*} 前缀。
 *
 * <ul>
 *   <li>{@code provider}：模型供应商，{@code dashscope} / {@code volcengine} / {@code openai}。
 *   <li>{@code apiKey}：API Key；未配置时按 provider 回退到对应环境变量
 *       （{@code DASHSCOPE_API_KEY} / {@code VOLC_ARK_API_KEY} / {@code OPENAI_API_KEY}）。
 *   <li>{@code baseUrl}：自定义 endpoint，OpenAI 兼容协议（火山方舟、自建网关）必填。
 *   <li>{@code modelName}：模型名 / 推理接入点 ID。
 *   <li>{@code stream}：是否启用底层模型流式输出。
 *   <li>{@code enableThinking}：是否开启 thinking 模式（仅 DashScope 支持）。
 *   <li>{@code requireBookingApproval}：是否对 {@code book_ticket} / {@code cancel_order} 启用 HITL 二次确认。
 * </ul>
 */
@Data
@ConfigurationProperties(prefix = "flight-agent")
public class FlightAgentProperties {

    private String provider = "dashscope";
    private String apiKey;
    private String baseUrl;
    private String modelName = "qwen-max";
    private boolean stream = true;
    private boolean enableThinking = false;
    private boolean requireBookingApproval = true;
}

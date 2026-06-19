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

import io.agentscope.harness.agent.HarnessAgent;
import io.agentscope.core.formatter.dashscope.DashScopeChatFormatter;
import io.agentscope.core.middleware.MiddlewareBase;
import io.agentscope.core.model.ChatModelBase;
import io.agentscope.core.model.DashScopeChatModel;
import io.agentscope.core.model.OpenAIChatModel;
import io.agentscope.core.permission.PermissionBehavior;
import io.agentscope.core.permission.PermissionContextState;
import io.agentscope.core.permission.PermissionMode;
import io.agentscope.core.permission.PermissionRule;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.examples.flight.tools.FlightTools;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Agent 装配中心：构建 {@link Toolkit} 与 {@link HarnessAgent} Bean。
 *
 * <ul>
 *   <li>按 {@code flight-agent.provider} 选择模型供应商：
 *       <ul>
 *         <li>{@code dashscope}（默认）：阿里云灵积，使用 {@link DashScopeChatModel}；
 *         <li>{@code volcengine}：火山方舟（含豆包 codingplan），走 OpenAI 兼容协议，
 *             用 {@link OpenAIChatModel} + 自定义 {@code baseUrl}；
 *         <li>{@code openai}：标准 OpenAI 或任何 OpenAI 兼容网关。
 *       </ul>
 *   <li>自动注入 {@code List<MiddlewareBase>}，让 {@code AuditMiddleware} 等横切组件随 Agent 生效；
 *   <li>当 {@code flight-agent.require-booking-approval=true} 时，通过 {@link PermissionContextState}
 *       以 {@link PermissionMode#BYPASS} 兜底放行其他工具，仅对 {@code book_ticket} /
 *       {@code cancel_order} 添加 {@link PermissionBehavior#ASK} 规则，触发 HITL 二次确认。
 * </ul>
 */
@Configuration
@EnableConfigurationProperties(FlightAgentProperties.class)
public class FlightAgentConfig {

    private static final String SYSTEM_PROMPT =
            "你是一个专业的机票预订助手。你的工作流程：\n"
                    + "1. 先和用户确认完整的出行需求：出发城市、到达城市、出发日期（必要时含返程）、乘客人数、舱位偏好。\n"
                    + "2. 调用 search_flights 查询可选航班，按价格/时间给用户提供 2-3 个最优组合。\n"
                    + "3. 用户选定后，调用 query_price 二次确认报价（含税费）。\n"
                    + "4. 调用 hold_seat 占座，再次复述订单详情让用户确认。\n"
                    + "5. 用户明确同意后，才能调用 book_ticket 出票。\n"
                    + "6. 用户问「我之前的订单」「订单号 XXX 现在什么状态」时，调用 query_order_by_id 或 list_orders。\n"
                    + "7. 涉及改签或取消时，调用 cancel_order，并提醒退改签规则。\n"
                    + "原则：日期、城市、价格、订单状态必须以工具返回结果为准，禁止编造航班号、价格或订单号。";

    private static final String VOLC_DEFAULT_BASE_URL = "https://ark.cn-beijing.volces.com/api/v3";

    @Bean
    public Toolkit flightToolkit(FlightTools flightTools) {
        Toolkit toolkit = new Toolkit();
        toolkit.registerTool(flightTools);
        return toolkit;
    }

    @Bean
    public HarnessAgent flightAgent(Toolkit flightToolkit,
                                    FlightAgentProperties props,
                                    List<MiddlewareBase> middlewares) {
        ChatModelBase model = buildModel(props);

        HarnessAgent.Builder builder =
                HarnessAgent.builder()
                        .name("FlightAgent")
                        .sysPrompt(SYSTEM_PROMPT)
                        .model(model)
                        .toolkit(flightToolkit)
                        .middlewares(middlewares);

        // 权限策略：
        //  - require-booking-approval=true ：BYPASS 兜底放行，仅对 book_ticket / cancel_order 显式 ASK
        //  - require-booking-approval=false：纯 BYPASS，所有工具静默放行
        // 注意：不要用 PermissionMode.DEFAULT —— 它的语义是"未显式 ALLOW 一律 ASK"，会把
        // search_flights 之类只读工具也卡进 HITL；只有空规则 + isTrivial() 短路时才不会触发引擎，
        // 但一旦后续加任何规则就会立刻变成"全部要求确认"，是个隐藏地雷。
        PermissionContextState.Builder permBuilder =
                PermissionContextState.builder().mode(PermissionMode.BYPASS);
        if (props.isRequireBookingApproval()) {
            permBuilder
                    .addAskRule(
                            "book_ticket",
                            new PermissionRule(
                                    "book_ticket", null, PermissionBehavior.ASK, "policy"))
                    .addAskRule(
                            "cancel_order",
                            new PermissionRule(
                                    "cancel_order", null, PermissionBehavior.ASK, "policy"));
        }
        builder.permissionContext(permBuilder.build());

        return builder.build();
    }

    private ChatModelBase buildModel(FlightAgentProperties props) {
        String provider =
                props.getProvider() == null ? "dashscope" : props.getProvider().toLowerCase();
        return switch (provider) {
            case "volcengine", "volc", "ark" -> buildVolcengineModel(props);
            case "openai" -> buildOpenAiModel(props);
            default -> buildDashScopeModel(props);
        };
    }

    private ChatModelBase buildDashScopeModel(FlightAgentProperties props) {
        String apiKey = resolveApiKey(props, "DASHSCOPE_API_KEY");
        return DashScopeChatModel.builder().apiKey(apiKey).modelName(props.getModelName()).stream(
                        props.isStream())
                .enableThinking(props.isEnableThinking())
                .formatter(new DashScopeChatFormatter())
                .build();
    }

    private ChatModelBase buildVolcengineModel(FlightAgentProperties props) {
        String apiKey = resolveApiKey(props, "VOLC_ARK_API_KEY", "ARK_API_KEY");
        String baseUrl = props.getBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            baseUrl = VOLC_DEFAULT_BASE_URL;
        }
        return OpenAIChatModel.builder()
                .apiKey(apiKey)
                .baseUrl(baseUrl)
                .modelName(props.getModelName())
                .stream(props.isStream())
                .build();
    }

    private ChatModelBase buildOpenAiModel(FlightAgentProperties props) {
        String apiKey = resolveApiKey(props, "OPENAI_API_KEY");
        OpenAIChatModel.Builder b =
                OpenAIChatModel.builder().apiKey(apiKey).modelName(props.getModelName()).stream(
                        props.isStream());
        if (props.getBaseUrl() != null && !props.getBaseUrl().isBlank()) {
            b.baseUrl(props.getBaseUrl());
        }
        return b.build();
    }

    private String resolveApiKey(FlightAgentProperties props, String... envFallbacks) {
        String apiKey = props.getApiKey();
        if (apiKey != null && !apiKey.isBlank()) {
            return apiKey;
        }
        for (String env : envFallbacks) {
            String v = System.getenv(env);
            if (v != null && !v.isBlank()) {
                return v;
            }
        }
        throw new IllegalStateException(
                "API key is missing for provider="
                        + props.getProvider()
                        + ". Set flight-agent.api-key or one of env vars: "
                        + String.join(", ", envFallbacks));
    }
}

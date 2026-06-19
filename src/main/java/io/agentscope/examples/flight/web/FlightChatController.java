/*
 * Copyright 2024-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 */
package io.agentscope.examples.flight.web;

import io.agentscope.harness.agent.HarnessAgent;
import io.agentscope.core.event.AgentEndEvent;
import io.agentscope.core.event.AgentEvent;
import io.agentscope.core.event.ConfirmResult;
import io.agentscope.core.event.RequireUserConfirmEvent;
import io.agentscope.core.event.TextBlockDeltaEvent;
import io.agentscope.core.event.ToolCallStartEvent;
import io.agentscope.core.event.ToolResultEndEvent;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.ToolUseBlock;
import io.agentscope.core.message.UserMessage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * Agent 的 HTTP 入口：
 *
 * <ul>
 *   <li>{@code POST /api/chat}：非流式，一次性返回完整回复 + {@code GenerateReason}（含 HITL 状态）。
 *   <li>{@code POST /api/chat/stream}：SSE 流式，把底层 {@code AgentEvent} 投影成
 *       {@code delta} / {@code tool} / {@code tool_result} / {@code require_confirm} / {@code done} 事件。
 * </ul>
 *
 * <p>HITL：当模型决定调用 {@code book_ticket} / {@code cancel_order} 时，框架会发出
 * {@link RequireUserConfirmEvent} 并把会话挂起在 {@code PERMISSION_ASKING}。Controller 把
 * 待确认的 {@link ToolUseBlock} 缓存到 {@link #pendingAsk}，前端再次提交时携带 {@code confirm}
 * 字段（true/false），Controller 把它包装成 {@link ConfirmResult} 通过
 * {@link Msg#METADATA_CONFIRM_RESULTS} 元数据下发，从而恢复执行。
 *
 * <p>注意：当前实现按"单 session 单进程"假设保存 pending；多用户场景请按 sessionId 拆分缓存。
 */
@RestController
@RequestMapping("/api")
public class FlightChatController {

    private final HarnessAgent agent;
    private final AtomicReference<List<ToolUseBlock>> pendingAsk = new AtomicReference<>(List.of());

    public FlightChatController(HarnessAgent agent) {
        this.agent = agent;
    }

    @PostMapping(value = "/chat", consumes = MediaType.APPLICATION_JSON_VALUE)
    public Mono<Map<String, Object>> chat(@RequestBody ChatRequest req) {
        List<Msg> input = buildInput(req);
        StringBuilder text = new StringBuilder();
        List<ToolUseBlock> seenAsk = new ArrayList<>();

        return agent.streamEvents(input)
                .subscribeOn(Schedulers.boundedElastic())
                .doOnNext(
                        ev -> {
                            if (ev instanceof TextBlockDeltaEvent t) {
                                text.append(t.getDelta() == null ? "" : t.getDelta());
                            } else if (ev instanceof RequireUserConfirmEvent r) {
                                seenAsk.addAll(r.getToolCalls());
                            }
                        })
                .then(
                        Mono.fromCallable(
                                () -> {
                                    boolean awaiting = !seenAsk.isEmpty();
                                    pendingAsk.set(awaiting ? List.copyOf(seenAsk) : List.of());
                                    String reply =
                                            text.length() > 0
                                                    ? text.toString()
                                                    : (awaiting ? buildAskingPrompt(seenAsk) : "");
                                    return Map.<String, Object>of(
                                            "reply",
                                            reply,
                                            "reason",
                                            awaiting ? "PERMISSION_ASKING" : "NORMAL",
                                            "awaitingApproval",
                                            awaiting,
                                            "pendingTools",
                                            toToolPayload(seenAsk));
                                }));
    }

    @PostMapping(
            value = "/chat/stream",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> chatStream(@RequestBody ChatRequest req) {
        List<Msg> input = buildInput(req);
        List<ToolUseBlock> seen = new ArrayList<>();

        return agent.streamEvents(input)
                .subscribeOn(Schedulers.boundedElastic())
                .doOnNext(
                        event -> {
                            if (event instanceof RequireUserConfirmEvent e) {
                                seen.addAll(e.getToolCalls());
                            }
                        })
                .doFinally(sig -> pendingAsk.set(seen.isEmpty() ? List.of() : List.copyOf(seen)))
                .flatMap(FlightChatController::toSse);
    }

    private List<Msg> buildInput(ChatRequest req) {
        if (req.confirm() != null) {
            List<ToolUseBlock> targets = pendingAsk.get();
            if (targets == null || targets.isEmpty()) {
                throw new IllegalStateException(
                        "No pending tool calls awaiting confirmation. Send a normal message"
                                + " first.");
            }
            List<ConfirmResult> results = new ArrayList<>(targets.size());
            for (ToolUseBlock t : targets) {
                results.add(new ConfirmResult(req.confirm(), t, null));
            }
            Map<String, Object> meta = new HashMap<>();
            meta.put(Msg.METADATA_CONFIRM_RESULTS, results);
            String label = req.confirm() ? "[confirm]" : "[deny]";
            String text =
                    (req.message() == null || req.message().isBlank()) ? label : req.message();
            Msg confirmMsg =
                    Msg.builder()
                            .name("user")
                            .role(MsgRole.USER)
                            .textContent(text)
                            .metadata(meta)
                            .build();
            // 一次性消费完，避免重复使用同一组待确认项
            pendingAsk.set(List.of());
            return List.of(confirmMsg);
        }
        return List.of(new UserMessage("user", req.message() == null ? "" : req.message()));
    }

    private static String buildAskingPrompt(List<ToolUseBlock> tools) {
        StringBuilder sb = new StringBuilder("以下工具调用需要你确认：\n");
        for (ToolUseBlock t : tools) {
            sb.append("- ").append(t.getName()).append("  args=").append(t.getInput()).append('\n');
        }
        sb.append("请回复 confirm=true 同意 / confirm=false 拒绝。");
        return sb.toString();
    }

    private static List<Map<String, Object>> toToolPayload(List<ToolUseBlock> tools) {
        List<Map<String, Object>> out = new ArrayList<>(tools.size());
        for (ToolUseBlock t : tools) {
            out.add(
                    Map.of(
                            "callId", t.getId() == null ? "" : t.getId(),
                            "toolName", t.getName() == null ? "" : t.getName(),
                            "args", t.getInput() == null ? Map.of() : t.getInput()));
        }
        return out;
    }

    private static Flux<ServerSentEvent<String>> toSse(AgentEvent event) {
        if (event instanceof TextBlockDeltaEvent e) {
            return Flux.just(ServerSentEvent.builder(e.getDelta()).event("delta").build());
        }
        if (event instanceof ToolCallStartEvent e) {
            String payload =
                    String.format(
                            "{\"toolName\":\"%s\",\"callId\":\"%s\"}",
                            escape(e.getToolCallName()), escape(e.getToolCallId()));
            return Flux.just(ServerSentEvent.builder(payload).event("tool").build());
        }
        if (event instanceof ToolResultEndEvent e) {
            String payload =
                    String.format(
                            "{\"callId\":\"%s\",\"state\":\"%s\"}",
                            escape(e.getToolCallId()), escape(String.valueOf(e.getState())));
            return Flux.just(ServerSentEvent.builder(payload).event("tool_result").build());
        }
        if (event instanceof RequireUserConfirmEvent e) {
            StringBuilder sb = new StringBuilder("{\"toolCalls\":[");
            boolean first = true;
            for (ToolUseBlock t : e.getToolCalls()) {
                if (!first) {
                    sb.append(',');
                }
                first = false;
                sb.append("{\"callId\":\"")
                        .append(escape(t.getId()))
                        .append("\",\"toolName\":\"")
                        .append(escape(t.getName()))
                        .append("\"}");
            }
            sb.append("]}");
            return Flux.just(
                    ServerSentEvent.builder(sb.toString()).event("require_confirm").build());
        }
        if (event instanceof AgentEndEvent e) {
            return Flux.just(
                    ServerSentEvent.builder("{\"replyId\":\"" + escape(e.getReplyId()) + "\"}")
                            .event("done")
                            .build());
        }
        return Flux.empty();
    }

    private static String escape(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    /**
     * 请求体。{@code confirm} 非 null 时进入 HITL 确认路径：true=同意 pending 工具调用、false=拒绝；
     * 普通对话置 null（前端不传该字段即可）。
     */
    public record ChatRequest(String message, Boolean confirm) {}
}

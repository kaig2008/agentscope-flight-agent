/*
 * Copyright 2024-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 */
package io.agentscope.examples.flight.middleware;

import io.agentscope.core.agent.Agent;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.event.AgentEvent;
import io.agentscope.core.message.ToolUseBlock;
import io.agentscope.core.middleware.ActingInput;
import io.agentscope.core.middleware.MiddlewareBase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.util.function.Function;

/**
 * 审计中间件：每次工具调用都会落一条 INFO 日志。生产环境可改为写入审计表
 * （如 {@code flight_audit_log}）以满足合规与回溯需求。
 *
 * <p>这是 AgentScope 框架原生的横切方案，用于替代旧版的 {@code PreActingHook}。
 * 它运行在 Agent 的响应式管道中，可以看到 LLM 想调用的所有工具，包括被
 * Permission 引擎拦下做 HITL 的工具。
 */
@Component
public class AuditMiddleware implements MiddlewareBase {

    private static final Logger log = LoggerFactory.getLogger(AuditMiddleware.class);

    @Override
    public Flux<AgentEvent> onActing(Agent agent,
                                     RuntimeContext ctx,
                                     ActingInput input,
                                     Function<ActingInput, Flux<AgentEvent>> next) {
        for (ToolUseBlock call : input.toolCalls()) {
            log.info("[AUDIT] agent={} tool={} args={}", agent.getName(), call.getName(), call.getInput());
        }
        return next.apply(input);
    }
}

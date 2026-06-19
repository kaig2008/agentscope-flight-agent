/*
 * Copyright 2024-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 */
package io.agentscope.examples.flight;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 机票预订 Agent 的 Spring Boot 启动类。
 *
 * <p>采用混合架构：HarnessAgent 负责对话编排与工具调用</p>
 * <p>传统的 Repo / Service / Validator / Formatter 层负责持久化与业务规则</p>
 *
 */
@SpringBootApplication(scanBasePackages = "io.agentscope.examples.flight")
public class FlightAgentApp {

    public static void main(String[] args) {
        SpringApplication.run(FlightAgentApp.class, args);
    }
}

# Flight Booking Agent

一个基于 AgentScope Java 的机票预订智能体示例项目，使用 Spring Boot WebFlux 提供 HTTP/SSE 接口，并通过 HarnessAgent、Tool Calling、HITL 人工确认、JPA 持久化等能力串起完整的机票预订原型。

## 项目目标

本项目的目标是展示如何用 AgentScope Java 构建一个具备实际业务结构的对话式机票预订 Agent，而不是只停留在单轮问答或简单工具调用示例。

它重点覆盖以下能力：

- 多轮自然语言对话中的机票需求收集、航班搜索、报价确认、占座、出票和订单查询。
- 通过 HarnessAgent 让模型负责对话理解、流程推进和工具参数抽取。
- 通过传统 Java 分层承载确定性业务逻辑，包括校验、事务、持久化和返回格式化。
- 对 `book_ticket`、`cancel_order` 等高风险操作启用 HITL 人工二次确认。
- 同时支持普通 JSON 响应和 SSE 流式响应，便于前端实时展示 token、工具调用和确认状态。
- 支持 DashScope、火山方舟和 OpenAI 兼容协议等多模型 Provider 切换。

## 技术栈

- Java 17
- Spring Boot WebFlux
- AgentScope Java
- HarnessAgent + Toolkit + `@Tool`
- AgentScope Permission HITL
- AgentScope Middleware
- Spring Data JPA
- H2 文件数据库
- Maven
- 原生 HTML/JavaScript 调试前端

## 技术架构

本项目采用混合架构：

- HarnessAgent 负责“理解与决策”：对话路由、参数抽取、工具选择、用户追问。
- Java 业务层负责“规则与执行”：业务校验、事务封装、订单持久化、返回值序列化。

整体调用链如下：

```text
浏览器 / HTTP Client
        │
        ▼
FlightChatController
        │
        ▼
HarnessAgent
        │
        ├── Permission Engine：对出票/取消订单触发人工确认
        ├── AuditMiddleware：记录工具调用审计日志
        │
        ▼
FlightTools @Tool
        │
        ├── BookingValidator：航线、价格、证件等业务规则校验
        ├── OrderQueryService：订单创建、查询、取消事务封装
        ├── OrderFormatter：工具返回值确定性 JSON 序列化
        │
        ▼
FlightOrderRepository
        │
        ▼
H2 DB
```

### 核心模块

| 模块 | 职责 |
|---|---|
| `FlightAgentApp` | Spring Boot 应用入口 |
| `config/FlightAgentConfig` | 装配模型、Toolkit、HarnessAgent、Permission 和 Middleware |
| `config/FlightAgentProperties` | 绑定 `flight-agent.*` 配置项 |
| `web/FlightChatController` | 提供 `/api/chat` 和 `/api/chat/stream` 对话接口 |
| `tools/FlightTools` | 暴露给 LLM 的工具集合，包括搜索、报价、占座、出票、取消和订单查询 |
| `validator/BookingValidator` | 执行不能交给 LLM 决定的业务规则 |
| `service/OrderQueryService` | 封装订单领域操作和事务边界 |
| `formatter/OrderFormatter` | 将工具返回值格式化为稳定结构，降低模型编造风险 |
| `repo/FlightOrderRepository` | Spring Data JPA Repository |
| `repo/FlightOrderEntity` | 订单 JPA 实体 |
| `middleware/AuditMiddleware` | 基于 AgentScope Middleware 的工具调用审计 |
| `resources/static/index.html` | 内置调试前端 |

## 项目结构及包功能说明

```text
flight-agent/
├── pom.xml
├── README.md
├── README_zh.md
├── docs/
│   ├── pingjia.md
│   └── 架构对比.md
└── src/main/
    ├── java/io/agentscope/examples/flight/
    │   ├── FlightAgentApp.java
    │   ├── config/
    │   ├── domain/
    │   ├── formatter/
    │   ├── middleware/
    │   ├── repo/
    │   ├── service/
    │   ├── tools/
    │   ├── util/
    │   ├── validator/
    │   └── web/
    └── resources/
        ├── application.yml
        └── static/index.html
```

### Java 包说明

| 包路径 | 功能说明 |
|---|---|
| `io.agentscope.examples.flight` | 应用根包，包含 Spring Boot 启动类 `FlightAgentApp` |
| `config` | Agent 和模型配置层，负责读取 `flight-agent.*` 配置、创建模型实例、注册工具、装配 `HarnessAgent`、配置 HITL 权限规则和 Middleware |
| `domain` | 业务领域对象，表示航班报价、预订记录等非持久化业务数据结构 |
| `tools` | Agent 工具层，定义 LLM 可调用的 `@Tool` 方法，是 HarnessAgent 与业务代码之间的边界 |
| `validator` | 业务规则校验层，集中处理价格上限、航线限制、证件号等不能交给 LLM 判断的确定性规则 |
| `service` | 领域服务层，封装订单创建、查询、取消等事务性业务操作 |
| `repo` | 持久化层，包含 JPA Entity 和 Spring Data Repository，当前使用 H2 文件数据库 |
| `formatter` | 工具结果格式化层，将订单、航班、错误信息序列化为稳定结构，供模型复述给用户 |
| `middleware` | AgentScope Middleware 扩展点，当前用于记录工具调用审计日志 |
| `web` | Web 接入层，提供普通 JSON 对话接口和 SSE 流式对话接口，并处理 HITL 确认恢复协议 |
| `util` | 通用小工具类，目前用于字符串或时间等轻量格式化辅助 |

### 资源目录说明

| 路径 | 功能说明 |
|---|---|
| `src/main/resources/application.yml` | Spring Boot 与 `flight-agent.*` 配置文件，包含服务端口、数据源、模型 Provider、模型名、base URL、HITL 开关等配置 |
| `src/main/resources/static/index.html` | 内置 Web 调试页面，支持普通模式、SSE 流式模式、工具调用状态展示和 HITL 同意/拒绝操作 |
| `docs/架构对比.md` | 说明传统 NLU 状态机架构与当前 ReAct 混合架构的取舍 |
| `docs/pingjia.md` | 项目评价与后续改进建议 |

## 业务流程

当前 Agent 的主要订票流程为：

1. 收集用户出行需求：出发地、目的地、日期、乘客人数、舱位偏好等。
2. 调用 `search_flights` 搜索候选航班。
3. 调用 `query_price` 二次确认报价。
4. 调用 `hold_seat` 临时占座。
5. 在用户明确同意后，调用 `book_ticket` 出票。
6. 出票或取消订单前，Permission Engine 触发 HITL 确认。
7. 用户可通过 `query_order_by_id` 或 `list_orders` 查询订单。
8. 用户取消订单时，调用 `cancel_order` 并返回退款信息。

当前工具中，航班搜索、报价和占座是 mock 实现；出票、取消和订单查询通过 JPA 写入/读取 H2 文件数据库。

## HITL 人工确认机制

当 `flight-agent.require-booking-approval=true` 时，系统只对以下工具触发人工确认：

- `book_ticket`
- `cancel_order`

触发确认时，AgentScope 会发出 `RequireUserConfirmEvent`。后端将待确认工具调用缓存起来，并要求前端或调用方再次提交：

```json
{
  "message": "同意出票",
  "confirm": true
}
```

或：

```json
{
  "message": "拒绝出票",
  "confirm": false
}
```

后端会将确认结果包装成 `ConfirmResult`，通过 `Msg.METADATA_CONFIRM_RESULTS` 交回 AgentScope 恢复执行。

## 接口

### 普通对话

```bash
curl -X POST http://localhost:8088/api/chat \
  -H 'content-type: application/json' \
  -d '{"message":"我想订 6 月 20 日北京到上海的机票，经济舱"}'
```

### SSE 流式对话

```bash
curl -N -X POST http://localhost:8088/api/chat/stream \
  -H 'content-type: application/json' \
  -d '{"message":"6/20 北京到上海经济舱"}'
```

SSE 事件包括：

| event | 含义 |
|---|---|
| `delta` | 模型文本增量 |
| `tool` | 工具调用开始 |
| `tool_result` | 工具调用结束 |
| `require_confirm` | 需要人工确认 |
| `done` | 本轮响应结束 |

## 启动方式

启动前需要先配置 LLM 连接参数。应用通过 `flight-agent.*` 配置连接模型，推荐使用环境变量覆盖 `src/main/resources/application.yml` 中的默认值。

### DashScope

```bash
export FLIGHT_AGENT_PROVIDER=dashscope
export DASHSCOPE_API_KEY=sk-xxxx
export FLIGHT_AGENT_MODEL=qwen-max
```

### 火山方舟

```bash
export FLIGHT_AGENT_PROVIDER=volcengine
export FLIGHT_AGENT_API_KEY=ark-xxxx
export FLIGHT_AGENT_BASE_URL=https://ark.cn-beijing.volces.com/api/v3
export FLIGHT_AGENT_MODEL=doubao-seed-1-6-250615
```

如果使用火山方舟 codingplan 接口，可将 `FLIGHT_AGENT_BASE_URL` 设置为：

```bash
export FLIGHT_AGENT_BASE_URL=https://ark.cn-beijing.volces.com/api/coding/v3
export FLIGHT_AGENT_MODEL=ark-code-latest
```

### OpenAI 或 OpenAI 兼容网关

```bash
export FLIGHT_AGENT_PROVIDER=openai
export OPENAI_API_KEY=sk-xxxx
export FLIGHT_AGENT_MODEL=gpt-4o-mini
# 如使用自建或第三方 OpenAI 兼容网关，再配置：
export FLIGHT_AGENT_BASE_URL=https://your-openai-compatible-endpoint/v1
```

### 通用 LLM 参数

| 环境变量 | 对应配置 | 说明 |
|---|---|---|
| `FLIGHT_AGENT_PROVIDER` | `flight-agent.provider` | 模型供应商：`dashscope`、`volcengine`、`openai` |
| `FLIGHT_AGENT_API_KEY` | `flight-agent.api-key` | 通用 API Key 覆盖项，优先级高于 provider 专属环境变量 |
| `DASHSCOPE_API_KEY` | - | DashScope 专用 API Key |
| `VOLC_ARK_API_KEY` / `ARK_API_KEY` | - | 火山方舟专用 API Key |
| `OPENAI_API_KEY` | - | OpenAI 专用 API Key |
| `FLIGHT_AGENT_BASE_URL` | `flight-agent.base-url` | OpenAI 兼容协议 endpoint；火山方舟或兼容网关通常需要配置 |
| `FLIGHT_AGENT_MODEL` | `flight-agent.model-name` | 模型名或推理接入点 ID |

启动应用：

```bash
mvn spring-boot:run
```

应用默认监听：

```text
http://localhost:8088
```

浏览器访问根路径即可打开内置调试前端：

```text
http://localhost:8088/
```

## 配置

主要配置位于 `src/main/resources/application.yml`：

| 配置 | 说明 |
|---|---|
| `server.port` | HTTP 服务端口，默认 `8088` |
| `flight-agent.provider` | 模型供应商：`dashscope`、`volcengine`、`openai` |
| `flight-agent.api-key` | 模型 API Key，可由 `FLIGHT_AGENT_API_KEY` 覆盖 |
| `flight-agent.base-url` | OpenAI 兼容协议 endpoint |
| `flight-agent.model-name` | 模型名或推理接入点 ID |
| `flight-agent.stream` | 是否启用模型流式输出 |
| `flight-agent.enable-thinking` | 是否启用 thinking 模式 |
| `flight-agent.require-booking-approval` | 是否对出票/取消订单启用 HITL |
| `flight-agent.validator.max-price` | 单笔票价上限 |

H2 文件数据库默认位于：

```text
~/.agentscope-flight-agent/db.mv.db
```

## 构建与测试

```bash
# 编译
mvn compile

# 运行测试
mvn test

# 打包
mvn package
```

运行单个测试类或方法：

```bash
mvn -Dtest=ClassNameTest test
mvn -Dtest=ClassNameTest#methodName test
```

## 当前限制

- `HarnessAgent` 和 HITL pending 状态当前按单进程单会话设计，多用户或多浏览器标签页会互相影响。
- Agent memory 为进程内状态，应用重启后丢失。
- System prompt 当前写在 `FlightAgentConfig.java` 中，调整 prompt 需要重新编译。
- 航班搜索、报价和占座仍是 mock 实现，真实生产接入需要替换为 GDS、OTA、航司接口或 MCP Server。

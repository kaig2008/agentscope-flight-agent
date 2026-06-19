# Flight Booking Agent

基于 AgentScope Java 2.0 的机票预订智能体示例项目。项目使用 Spring Boot WebFlux 对外提供普通 HTTP 与 SSE 流式接口，通过 `HarnessAgent`、Tool Calling、HITL 人工确认、Middleware 审计和 JPA 持久化，演示一个具备业务分层的对话式订票 Agent 原型。

## 项目定位

本项目不是单轮问答示例，而是一个面向业务流程的 Agent 工程样板。它展示了如何让大模型负责自然语言理解、流程推进和工具参数抽取，同时将关键业务规则、事务和持久化留在确定性的 Java 代码中。

核心目标：

- 支持多轮机票预订对话，包括需求收集、航班搜索、报价确认、占座、出票、订单查询和取消订单。
- 使用 `HarnessAgent` 编排对话和工具调用。
- 使用传统 Java 分层承载可测试、可审计的业务逻辑。
- 对出票和取消订单等高风险操作启用 HITL 人工确认。
- 同时提供普通 JSON 响应和 SSE 流式响应，便于前端实时展示模型输出和工具调用状态。
- 支持 DashScope、火山方舟和 OpenAI 兼容协议模型接入。

## 技术栈

| 类别 | 技术 |
|---|---|
| 语言与构建 | Java 17, Maven |
| Web 框架 | Spring Boot WebFlux |
| Agent 框架 | AgentScope Java 2.0, `HarnessAgent`, Toolkit, `@Tool` |
| 安全确认 | AgentScope Permission HITL |
| 横切能力 | AgentScope Middleware |
| 持久化 | Spring Data JPA, H2 文件数据库 |
| 前端 | 静态 HTML/JavaScript 调试页面 |

## 功能概览

当前内置 7 个 Agent 工具：

| Tool | 说明 |
|---|---|
| `search_flights` | 搜索指定日期、出发地和目的地的候选航班 |
| `query_price` | 二次确认指定航班的最新价格和税费 |
| `hold_seat` | 为乘客临时占座并返回占座 ID |
| `book_ticket` | 正式出票，默认需要 HITL 确认 |
| `cancel_order` | 取消订单，默认需要 HITL 确认 |
| `query_order_by_id` | 按订单号查询订单详情 |
| `list_orders` | 按乘客姓名查询订单列表 |

其中航班搜索、报价和占座是 mock 实现；出票、取消和订单查询通过 JPA 写入或读取 H2 文件数据库。

## 技术架构

项目采用混合架构：

- `HarnessAgent` 负责理解用户意图、推进对话、选择工具和生成工具参数。
- Java 业务层负责执行业务规则、事务操作、持久化和稳定格式化输出。

```text
Browser / HTTP Client
        │
        ▼
FlightChatController
        │
        ▼
HarnessAgent
        │
        ├── Permission Engine：对 book_ticket / cancel_order 触发人工确认
        ├── AuditMiddleware：记录工具调用审计日志
        │
        ▼
FlightTools (@Tool)
        │
        ├── BookingValidator：航线、价格、证件等确定性业务校验
        ├── OrderQueryService：订单创建、查询、取消事务封装
        ├── OrderFormatter：工具返回值稳定序列化
        │
        ▼
FlightOrderRepository
        │
        ▼
H2 DB
```

## 项目结构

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

### 包职责

| 包/路径 | 说明 |
|---|---|
| `FlightAgentApp` | Spring Boot 应用入口 |
| `config` | 读取 `flight-agent.*` 配置，装配模型、Toolkit、`HarnessAgent`、Permission 和 Middleware |
| `domain` | 航班报价、预订记录等领域对象 |
| `tools` | LLM 可见的工具边界，定义 `@Tool` 方法 |
| `validator` | 价格上限、航线限制、证件号等确定性业务规则 |
| `service` | 订单创建、查询、取消等事务性业务操作 |
| `repo` | JPA Entity 与 Spring Data Repository |
| `formatter` | 工具返回值格式化，减少模型复述时的字段漂移 |
| `middleware` | AgentScope Middleware 扩展，当前用于工具调用审计 |
| `web` | HTTP/SSE 接入层，以及 HITL 确认恢复协议处理 |
| `resources/application.yml` | Spring Boot 和模型接入配置 |
| `resources/static/index.html` | 内置 Web 调试前端 |

## 业务流程

典型订票流程：

1. 用户提出出行需求。
2. Agent 收集出发地、目的地、日期、乘客信息、舱位偏好等必要信息。
3. 调用 `search_flights` 获取候选航班。
4. 用户选择航班后，调用 `query_price` 确认报价。
5. 调用 `hold_seat` 临时占座。
6. 用户明确同意出票后，调用 `book_ticket`。
7. Permission Engine 对出票请求触发 HITL 确认。
8. 用户确认后完成出票并持久化订单。
9. 用户可通过订单号或乘客姓名查询订单，也可取消订单。

## HITL 确认机制

当 `flight-agent.require-booking-approval=true` 时，系统会对以下工具启用人工确认：

- `book_ticket`
- `cancel_order`

触发确认后，AgentScope 会发出 `RequireUserConfirmEvent`。后端缓存待确认的工具调用，并要求调用方再次提交带 `confirm` 字段的请求。

同意：

```json
{
  "message": "同意出票",
  "confirm": true
}
```

拒绝：

```json
{
  "message": "拒绝出票",
  "confirm": false
}
```

后端将确认结果包装为 `ConfirmResult`，通过 `Msg.METADATA_CONFIRM_RESULTS` 交回 AgentScope，以恢复挂起的工具调用。

## 快速启动

### 1. 配置 LLM 参数

应用通过 `flight-agent.*` 配置连接模型，推荐使用环境变量覆盖 `src/main/resources/application.yml` 中的默认值。

DashScope：

```bash
export FLIGHT_AGENT_PROVIDER=dashscope
export DASHSCOPE_API_KEY=sk-xxxx
export FLIGHT_AGENT_MODEL=qwen-max
```

火山方舟：

```bash
export FLIGHT_AGENT_PROVIDER=volcengine
export FLIGHT_AGENT_API_KEY=ark-xxxx
export FLIGHT_AGENT_BASE_URL=https://ark.cn-beijing.volces.com/api/v3
export FLIGHT_AGENT_MODEL=doubao-seed-1-6-250615
```

火山方舟 codingplan：

```bash
export FLIGHT_AGENT_PROVIDER=volcengine
export FLIGHT_AGENT_API_KEY=ark-xxxx
export FLIGHT_AGENT_BASE_URL=https://ark.cn-beijing.volces.com/api/coding/v3
export FLIGHT_AGENT_MODEL=ark-code-latest
```

OpenAI 或 OpenAI 兼容网关：

```bash
export FLIGHT_AGENT_PROVIDER=openai
export OPENAI_API_KEY=sk-xxxx
export FLIGHT_AGENT_MODEL=gpt-4o-mini
export FLIGHT_AGENT_BASE_URL=https://your-openai-compatible-endpoint/v1
```

### 2. 启动应用

```bash
mvn spring-boot:run
```

应用默认监听：

```text
http://localhost:8088
```

### 3. 访问前端

浏览器打开：

```text
http://localhost:8088/
```

前端页面由 `src/main/resources/static/index.html` 提供，支持：

- 普通对话和 SSE 流式对话切换。
- Markdown 回复渲染。
- 工具调用状态展示。
- HITL 同意/拒绝操作。
- 常用订票和查询 prompt 快捷入口。

## API 使用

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

SSE 事件：

| event | 说明 |
|---|---|
| `delta` | 模型文本增量 |
| `tool` | 工具调用开始 |
| `tool_result` | 工具调用结束 |
| `require_confirm` | 工具调用需要人工确认 |
| `done` | 本轮响应结束 |

## 配置说明

主要配置位于 `src/main/resources/application.yml`。

| 配置 | 环境变量 | 说明 |
|---|---|---|
| `server.port` | - | HTTP 服务端口，默认 `8088` |
| `flight-agent.provider` | `FLIGHT_AGENT_PROVIDER` | 模型供应商：`dashscope`、`volcengine`、`openai` |
| `flight-agent.api-key` | `FLIGHT_AGENT_API_KEY` | 通用 API Key 覆盖项 |
| `flight-agent.base-url` | `FLIGHT_AGENT_BASE_URL` | OpenAI 兼容协议 endpoint |
| `flight-agent.model-name` | `FLIGHT_AGENT_MODEL` | 模型名或推理接入点 ID |
| `flight-agent.stream` | - | 是否启用模型流式输出 |
| `flight-agent.enable-thinking` | - | 是否启用 thinking 模式 |
| `flight-agent.require-booking-approval` | - | 是否对出票/取消订单启用 HITL |
| `flight-agent.validator.max-price` | - | 单笔票价上限 |

Provider 专用 API Key 环境变量：

| Provider | 环境变量 |
|---|---|
| DashScope | `DASHSCOPE_API_KEY` |
| 火山方舟 | `VOLC_ARK_API_KEY` 或 `ARK_API_KEY` |
| OpenAI | `OPENAI_API_KEY` |

H2 文件数据库默认位置：

```text
~/.agentscope-flight-agent/db.mv.db
```

## 开发命令

```bash
# 编译
mvn compile

# 运行测试
mvn test

# 打包
mvn package

# 运行单个测试类
mvn -Dtest=ClassNameTest test

# 运行单个测试方法
mvn -Dtest=ClassNameTest#methodName test
```

## 当前限制

- 当前 `HarnessAgent` Bean 和 `FlightChatController#pendingAsk` 按单进程单会话设计，多用户或多浏览器标签页会共享状态。
- Agent memory 为进程内状态，应用重启后会丢失。
- System prompt 当前写在 `FlightAgentConfig.java` 中，调整 prompt 需要重新编译。
- 航班搜索、报价和占座仍是 mock 实现，生产接入需要替换为 GDS、OTA、航司接口或 MCP Server。
- `agentscope-harness` 当前使用 `2.0.0-SNAPSHOT`，在干净环境或 CI 中需要确保 Maven 仓库可解析该版本。

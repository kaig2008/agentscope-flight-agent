# 项目评价

## 一、技术架构 ★★★★☆

**做得好的：**
- **分层清楚**：`web → agent(config) → tools → domain/repo` 是教科书式的 Spring Boot 分层，没有过度设计。
- **HITL 用对了姿势**：直接用框架的 `PermissionContextState` + `RequireUserConfirmEvent` + `Msg.METADATA_CONFIRM_RESULTS`，而不是自己在 `book_ticket` 工具里塞 `if (approved)` 这种脏 hack。这是和框架"长在一起"，不是粘在一起。
- **多 Provider 抽象**：`switch(provider)` + `OpenAIChatModel.baseUrl` 自定义，把火山方舟/DashScope/OpenAI 统一在一个 `ChatModelBase` 后面，业务代码无感知。
- **流式与非流式同源**：两个端点都基于 `streamEvents()`，`/api/chat` 只是把流"折叠"成 JSON——少一份代码、少一份分叉风险。

**值得改的：**
- **`pendingAsk` 是 `AtomicReference<List<...>>`，单进程单会话**：注释里也承认了。这是 demo 级容忍，不是模板级容忍——多 tab、多用户立刻互踩。生产化必须按 `sessionId` 分桶（`ConcurrentHashMap<String, List<ToolUseBlock>>`）。
- **没有 sessionId 概念**：整个 controller 假设"一个浏览器=一个 agent 进程"。`HarnessAgent` 是单例 Bean，意味着所有用户共享同一份 memory——这点必须在 README 里红字写出来。
- **System prompt 写死在 `FlightAgentConfig.java` 里**：调 prompt 要重新编译。生产化建议挪到 `application.yml` 或 `classpath:/prompts/system.md`。
- **API Key 写进了 `application.yml` 默认值**（看着像真 key）：`ark-a64bab78-...` 这种值不该进 git，哪怕是 demo。改成 `${FLIGHT_AGENT_API_KEY:}` 留空即可。

## 二、实用性 ★★★☆☆

**作为"机票 Agent 业务原型"——一般。** 工具全是 mock，价格写死，订单是 H2 内存表，没接 GDS/OTA，离"能上线"差至少 80%。这一点本来就是定位，不算缺陷。

**作为"Agent 工程的最小可运行样板"——很高。** 一条 `mvn spring-boot:run` 起来就能跑，前端还附带调试控制台（带表格、Markdown、HITL 同意/拒绝按钮）。新人 30 分钟就能改 prompt、加 tool、看到效果。这种"开箱即用"在内部脚手架里非常稀缺。

## 三、扩展性 ★★★★☆

**容易扩的：**
- 加工具：`@Tool` + `Toolkit#registerTool`，没有副作用面。
- 换模型：改 yml 一行。
- 加中间件：`List<MiddlewareBase>` 自动注入，`AuditMiddleware` 已经示范了切面如何接入。
- 改 HITL 范围：`PermissionRule` 列表加减就行。

**比较难扩的（也是模板要回答的问题）：**
- **多用户/多会话**：上面说了，需要 `sessionId` 改造。模板应当直接给出这个改造的占位代码（一段 `Map<String, AgentSession>`），而不是把这个坑留给使用者。
- **持久化 memory**：现在 HarnessAgent 的 memory 是进程内的，重启即丢。机票场景里"用户上次选了什么航班"消失会很尴尬。需要一个 `Memory` 实现的接入点示例。
- **Observability**：`AuditMiddleware` 是好开头，但 metrics（tool 调用耗时分布、token 消耗、HITL 通过率）、tracing（一次对话跨多次 LLM/tool 的因果链）目前都没有。模板应当至少示范一个 Micrometer counter。
- **错误兜底**：tool 抛异常、模型超时、SSE 客户端断开，目前的反应是"日志一行 + 500"。生产场景要有重试策略和优雅降级。

## 四、能否作为模板推广 ✅ 有条件

**适合作为模板的场景：**
- 内部 PoC / 黑客松起手脚手架
- 教学：演示 ReAct + Tool + HITL + 流式四件套
- 业务团队评估"AgentScope-Java 大概长什么样"的样板间

**不适合直接作为生产模板的场景：**
- 多租户 SaaS（缺 session 隔离）
- 任何带钱/带不可逆操作的场景，除非把 HITL 的 `pendingAsk` 改成 per-session

**如果要正式立成"官方推荐模板"，建议补这几样（按优先级）：**
1. **`sessionId` 切片** — 一次性把"单进程单会话"这个隐患干掉，参考实现别超 100 行。
2. **抽出 `prompts/` 目录** — system prompt、few-shot example 全部外置，模板使用者第一件事就是改这个，不该让他们改 Java。
3. **一组 `@SpringBootTest`** — 至少一条覆盖"search → hold → book → HITL approve → confirmed"的 happy path 集成测试，新人对着写新工具的测试有参照。
4. **`docs/extending.md`** — README_zh 已经覆盖大部分，但"加一个新 tool 需要改哪几个文件"做成 5 步的 cookbook 会让模板的复用价值翻倍。
5. **删掉 yml 里的真实 API Key 默认值**。
6. **加一个简单的 Dockerfile + docker-compose** — 模板被 fork 时第一件事往往是容器化。

## 总评

这是一个**结构端正、踩点准确、可读性优秀的 demo**。核心价值不在"机票"，而在它把 AgentScope-Java 里几个关键能力（ReAct / Toolkit / Permission HITL / Middleware / 流式事件）用一份最小 Spring Boot 工程串起来了，并且每一处都"按框架的方式做"，没有 workaround。

按现在的状态推广为**「示例项目 / 入门样板」**绰绰有余；要升格为**「生产模板 / starter」**，把上面的 1-3 项补齐就够了。我会把它放进内部 wiki 的 "如何用 AgentScope-Java 起一个新 Agent" 入口链接——这是一个值得被 fork 的起点。

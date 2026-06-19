# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Development Commands

This is a single-module Maven/Spring Boot project targeting Java 17.

```bash
# Compile
mvn compile

# Run the Spring Boot app on http://localhost:8088
mvn spring-boot:run

# Package the application JAR
mvn package

# Run all tests
mvn test

# Run a single test class
mvn -Dtest=ClassNameTest test

# Run a single test method
mvn -Dtest=ClassNameTest#methodName test
```

Runtime model configuration is read from `flight-agent.*` properties and environment variables. Set the provider-specific API key via environment variables such as `DASHSCOPE_API_KEY`, `VOLC_ARK_API_KEY`/`ARK_API_KEY`, or `OPENAI_API_KEY`; `FLIGHT_AGENT_PROVIDER`, `FLIGHT_AGENT_API_KEY`, `FLIGHT_AGENT_BASE_URL`, and `FLIGHT_AGENT_MODEL` override the defaults in `src/main/resources/application.yml`.

The H2 file database defaults to `~/.agentscope-flight-agent/db.mv.db`, with schema updates handled by JPA `ddl-auto: update`.

## High-Level Architecture

This project is a Spring Boot WebFlux flight-booking HarnessAgent built on AgentScope Java. The architecture is intentionally hybrid: the LLM-driven `HarnessAgent` handles conversation, routing, and tool argument extraction, while deterministic Java layers enforce business rules, persistence, and stable serialization.

Request flow:

```text
HTTP/SSE client
  -> FlightChatController
  -> singleton HarnessAgent configured in FlightAgentConfig
  -> FlightTools @Tool methods
  -> BookingValidator / OrderQueryService / OrderFormatter
  -> FlightOrderRepository
  -> H2 database
```

Key boundaries:

- `config/FlightAgentConfig.java` builds the `Toolkit`, model provider, singleton `HarnessAgent`, system prompt, middleware list, and AgentScope `PermissionContextState`.
- `web/FlightChatController.java` exposes `POST /api/chat` and `POST /api/chat/stream`. Both paths consume `agent.streamEvents(...)`; the non-streaming endpoint folds events into one JSON response, while the streaming endpoint maps events to SSE `delta`, `tool`, `tool_result`, `require_confirm`, and `done` events.
- `tools/FlightTools.java` is the only LLM-visible capability surface. Keep tool methods thin: validate inputs, call services, and format deterministic JSON-like results.
- `validator/BookingValidator.java` owns business constraints that must not be delegated to the model, including price limits, route restrictions, and passenger document validation.
- `service/OrderQueryService.java` owns transactional order operations. It is the layer that creates, queries, and cancels persisted orders.
- `formatter/OrderFormatter.java` centralizes deterministic serialization for tool return values so the model has stable data to summarize.
- `middleware/AuditMiddleware.java` is the AgentScope middleware hook used for tool-call audit logging.
- `repo/FlightOrderEntity.java` and `repo/FlightOrderRepository.java` are the JPA persistence layer.

## AgentScope/HITL Behavior

When `flight-agent.require-booking-approval=true`, `FlightAgentConfig` uses `PermissionMode.BYPASS` as the default and adds `ASK` rules only for `book_ticket` and `cancel_order`. Do not switch this to `PermissionMode.DEFAULT` unless you intend all non-explicitly-allowed tools to require confirmation.

HITL confirmation is a two-step protocol. On `RequireUserConfirmEvent`, `FlightChatController` caches pending `ToolUseBlock`s and returns/streams a confirmation request. A follow-up request with `confirm: true` or `confirm: false` is converted to `ConfirmResult` metadata via `Msg.METADATA_CONFIRM_RESULTS`; ordinary text like “yes” is not enough unless the `confirm` field is present.

The current controller and `HarnessAgent` are singleton/sessionless. `pendingAsk` is a single `AtomicReference`, so multiple users or browser tabs can interfere with each other. Any multi-user work should first introduce a `sessionId` boundary and per-session pending confirmations/agent memory.

## Frontend and Manual Testing

The static debug UI lives at `src/main/resources/static/index.html` and is served from `http://localhost:8088/` when the app is running. It supports normal and SSE modes, Markdown rendering, tool-call status display, and HITL approve/deny buttons.

Useful smoke-test commands after starting the server:

```bash
curl -X POST http://localhost:8088/api/chat \
  -H 'content-type: application/json' \
  -d '{"message":"我想订 6 月 20 日北京到上海的机票，经济舱"}'

curl -N -X POST http://localhost:8088/api/chat/stream \
  -H 'content-type: application/json' \
  -d '{"message":"6/20 北京到上海经济舱"}'
```

## Project Notes

- The README is `README_zh.md` and contains full API examples, configuration details, extension ideas, and known limitations.
- `docs/架构对比.md` explains why this repo favors a ReAct + traditional service-layer hybrid over a traditional NLU state machine.
- `docs/pingjia.md` records project evaluation and improvement priorities, including session isolation, externalized prompts, integration tests, and removing API-key defaults.
- The system prompt is currently embedded in `FlightAgentConfig.java`; changing it requires recompilation.
- Search/price/seat-hold tools are mock implementations. Persisted behavior is currently concentrated in ticket booking, cancellation, and order queries through JPA.

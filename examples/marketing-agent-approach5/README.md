# Marketing Agent — Approach 5 (Async Task SSE)

This example demonstrates **Approach 5**: the async 2-call LLM pattern for a performance
marketing multi-agent system built with Spring AI Alibaba.

## What this example demonstrates

- **Async 2-call pattern**: the orchestrator starts domain tasks with `start_{domain}_task`
  tools and later collects results with `get_{domain}_result` tools, allowing parallel
  background execution of all 4 sub-domain agents.
- **SSE streaming**: each running task's chunk stream is exposed via
  `GET /a2a/tasks/{taskId}/stream` as Server-Sent Events so clients can watch progress in
  real time.
- **4 remote A2A sub-domain agents**: campaign, audience, creative, inventory — all
  communicating over the A2A/SSE protocol.
- **Pure WebFlux stack**: the application uses `spring-boot-starter-webflux` (no MVC) so
  that the `RouterFunction` SSE endpoint and the `@RestController` coexist cleanly.

## Prerequisites

Four A2A sub-domain agent services must be reachable at runtime (or their URLs can be
overridden via environment variables):

| Domain    | Default URL               |
|-----------|---------------------------|
| campaign  | `http://localhost:8081`   |
| audience  | `http://localhost:8082`   |
| creative  | `http://localhost:8083`   |
| inventory | `http://localhost:8084`   |

## Environment variables

| Variable                | Description                          | Default                   |
|-------------------------|--------------------------------------|---------------------------|
| `AI_DASHSCOPE_API_KEY`  | DashScope API key (required)         | *(empty)*                 |
| `CAMPAIGN_AGENT_URL`    | Base URL of the campaign agent       | `http://localhost:8081`   |
| `AUDIENCE_AGENT_URL`    | Base URL of the audience agent       | `http://localhost:8082`   |
| `CREATIVE_AGENT_URL`    | Base URL of the creative agent       | `http://localhost:8083`   |
| `INVENTORY_AGENT_URL`   | Base URL of the inventory agent      | `http://localhost:8084`   |

## How to run

```bash
export AI_DASHSCOPE_API_KEY=your-key-here
./mvnw spring-boot:run -f examples/marketing-agent-approach5/pom.xml
```

## Endpoints

### `POST /marketing`

Invoke the marketing orchestrator agent.

**Request**
```json
{ "prompt": "Plan a Q4 campaign for our new product launch targeting millennials" }
```

**Response** — plain text with the synthesized marketing strategy.

**Example**
```bash
curl -s -X POST http://localhost:8080/marketing \
  -H "Content-Type: application/json" \
  -d '{"prompt": "Plan a Q4 campaign for our new product launch targeting millennials"}'
```

### `GET /a2a/tasks/{taskId}/stream`

Stream the progress of a running A2A sub-domain task as Server-Sent Events.

```bash
curl -N http://localhost:8080/a2a/tasks/{taskId}/stream
```

Returns `text/event-stream` with `data:` lines for each chunk and an `event: error` line
if the task fails.

# Marketing Agent - Approach 3 (Streaming Tool Callback)

This example demonstrates **Approach 3** for integrating streaming A2A tool execution with a Spring MVC application using `StreamingToolCallback` and `ApplicationEventPublisher`.

## Architecture

```
Client (SSE) ──> GET /marketing/stream ──> MarketingStreamController
                                              │ (listens for ToolStreamingChunkEvent)
                                              │
Client (POST) ─> POST /marketing ──> MarketingAgentController
                                        │
                                        ▼
                                   ReactAgent (orchestrator)
                                        │
                          ┌─────────────┼─────────────┐─────────────┐
                          ▼             ▼             ▼             ▼
                   campaign_agent  audience_agent creative_agent inventory_agent
                   (A2aStreamingTool wrapped with EventPublishingStreamingTool)
```

Each domain agent tool is an `A2aStreamingTool` wrapped with `EventPublishingStreamingTool` that publishes `ToolStreamingChunkEvent` via Spring's `ApplicationEventPublisher`. The `MarketingStreamController` listens for these events and pushes them to connected SSE clients.

## How It Works

1. **`EventPublishingStreamingTool`** — Decorates `A2aStreamingTool` to publish `ToolStreamingChunkEvent` for each streaming chunk
2. **`MarketingStreamController`** — SSE endpoint that listens for events via `@EventListener` and pushes to clients using `SseEmitter`
3. **`MarketingAgentController`** — Blocking POST endpoint that runs the full agent pipeline and returns the final result

## Endpoints

| Method | Path                | Description                                       |
|--------|---------------------|---------------------------------------------------|
| POST   | `/marketing`        | Execute the marketing agent (blocking, returns final result) |
| GET    | `/marketing/stream` | SSE endpoint for real-time tool streaming chunks  |

## Running

### Prerequisites

- JDK 17+
- Domain agent services running on ports 8081-8084 (or configure via environment variables)
- DashScope API key

### Start the application

```bash
export AI_DASHSCOPE_API_KEY=your-key-here
./mvnw -f examples/marketing-agent-approach3/pom.xml spring-boot:run
```

### Test

1. Connect to SSE stream:
   ```bash
   curl -N http://localhost:8080/marketing/stream
   ```

2. In another terminal, send a request:
   ```bash
   curl -X POST http://localhost:8080/marketing \
     -H "Content-Type: application/json" \
     -d '{"prompt": "Plan a social media campaign targeting millennials"}'
   ```

3. Watch real-time streaming chunks appear in the SSE terminal.

## Configuration

Configure via `application.yml` or environment variables:

```yaml
marketing:
  agent:
    agent-urls:
      campaign: http://localhost:8081
      audience: http://localhost:8082
      creative: http://localhost:8083
      inventory: http://localhost:8084
```

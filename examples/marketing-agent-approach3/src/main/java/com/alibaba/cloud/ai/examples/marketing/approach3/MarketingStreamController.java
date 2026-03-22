/*
 * Copyright 2025-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.alibaba.cloud.ai.examples.marketing.approach3;

import com.alibaba.cloud.ai.graph.agent.tool.ToolStreamingChunkEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * SSE controller that streams {@link ToolStreamingChunkEvent} events to connected clients.
 *
 * <p>
 * Clients connect to {@code GET /marketing/stream} to receive real-time streaming chunks
 * from tool executions. The controller listens for {@link ToolStreamingChunkEvent} events
 * published by the {@link MarketingAgentConfig.EventPublishingStreamingTool} wrapper and
 * pushes them to all connected SSE clients.
 * </p>
 *
 * <p>
 * Usage pattern:
 * </p>
 * <ol>
 *   <li>Client connects to {@code GET /marketing/stream} (SSE)</li>
 *   <li>Client sends {@code POST /marketing} with a prompt (in a separate request)</li>
 *   <li>As domain agents stream their responses, chunks are pushed via SSE</li>
 *   <li>The POST request completes with the final aggregated result</li>
 * </ol>
 *
 * @author disaster
 * @since 1.0.0
 */
@RestController
@RequestMapping("/marketing")
public class MarketingStreamController {

	private static final Logger logger = LoggerFactory.getLogger(MarketingStreamController.class);

	private static final long SSE_TIMEOUT_MS = 5 * 60 * 1000L; // 5 minutes

	private final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();

	/**
	 * SSE endpoint for streaming tool execution chunks.
	 *
	 * <p>
	 * Returns an {@link SseEmitter} that will receive tool streaming chunk events as
	 * they are published. The emitter automatically removes itself on completion,
	 * timeout, or error.
	 * </p>
	 * @return an SseEmitter for receiving streaming events
	 */
	@GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public SseEmitter stream() {
		SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);

		emitters.add(emitter);

		emitter.onCompletion(() -> emitters.remove(emitter));
		emitter.onTimeout(() -> emitters.remove(emitter));
		emitter.onError(e -> emitters.remove(emitter));

		logger.debug("New SSE client connected. Active clients: {}", emitters.size());
		return emitter;
	}

	/**
	 * Listens for {@link ToolStreamingChunkEvent} events and pushes them to all
	 * connected SSE clients.
	 * @param event the tool streaming chunk event
	 */
	@EventListener
	public void onToolStreamingChunk(ToolStreamingChunkEvent event) {
		if (emitters.isEmpty()) {
			return;
		}

		SseEmitter.SseEventBuilder sseEvent = SseEmitter.event()
			.name("tool-chunk")
			.data(new ToolChunkPayload(event.getAgentName(), event.getChunkText()));

		for (SseEmitter emitter : emitters) {
			try {
				emitter.send(sseEvent);
			}
			catch (IOException e) {
				logger.debug("Failed to send SSE event, removing client: {}", e.getMessage());
				emitters.remove(emitter);
			}
		}
	}

	/**
	 * Payload sent to SSE clients for each tool streaming chunk.
	 */
	record ToolChunkPayload(String agentName, String text) {
	}

}

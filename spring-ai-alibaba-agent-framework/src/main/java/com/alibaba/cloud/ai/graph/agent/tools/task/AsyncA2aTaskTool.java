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
package com.alibaba.cloud.ai.graph.agent.tools.task;

import com.alibaba.cloud.ai.graph.CompiledGraph;
import com.alibaba.cloud.ai.graph.NodeOutput;
import com.alibaba.cloud.ai.graph.RunnableConfig;
import com.alibaba.cloud.ai.graph.agent.a2a.A2aRemoteAgent;
import com.alibaba.cloud.ai.graph.streaming.StreamingOutput;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.util.Assert;
import reactor.core.publisher.Sinks;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;

/**
 * An LLM-callable {@link ToolCallback} that starts a remote A2A agent asynchronously,
 * registers the streaming result in {@link AsyncTaskRegistry}, and returns immediately
 * with a task ID.
 *
 * <p>
 * The LLM is expected to:
 * <ol>
 * <li>Call this tool with a prompt – receives {@code {"task_id":"...","status":"running"}}
 * immediately.</li>
 * <li>Call {@link GetTaskResultTool} with the returned task ID to block until the result
 * is ready.</li>
 * </ol>
 *
 * <p>
 * <strong>Note:</strong> This class is a normal synchronous tool that returns quickly. It
 * starts work asynchronously internally via {@link CompletableFuture#runAsync}.
 *
 * @author Spring AI Alibaba
 */
public class AsyncA2aTaskTool implements BiFunction<AsyncA2aTaskTool.Request, ToolContext, String> {

	private static final Logger log = LoggerFactory.getLogger(AsyncA2aTaskTool.class);

	private final String name;

	private final String description;

	private final A2aRemoteAgent remoteAgent;

	private final AsyncTaskRegistry registry;

	/**
	 * Creates a new {@code AsyncA2aTaskTool}.
	 * @param name tool name exposed to the LLM (e.g. {@code "start_research_task"})
	 * @param description tool description exposed to the LLM
	 * @param remoteAgent the A2A remote agent to invoke
	 * @param registry registry where task entries are stored
	 * @throws NullPointerException if any argument is {@code null}
	 */
	public AsyncA2aTaskTool(final String name, final String description, final A2aRemoteAgent remoteAgent,
			final AsyncTaskRegistry registry) {
		this.name = Objects.requireNonNull(name, "name must not be null");
		this.description = Objects.requireNonNull(description, "description must not be null");
		this.remoteAgent = Objects.requireNonNull(remoteAgent, "remoteAgent must not be null");
		this.registry = Objects.requireNonNull(registry, "registry must not be null");
	}

	@Override
	public String apply(final Request request, final ToolContext context) {
		Assert.hasText(request.prompt(), "Request prompt must not be null or empty");

		final String taskId = "task_" + UUID.randomUUID();

		// Multicast sink: allows one producer → multiple consumers with backpressure
		// buffering
		final Sinks.Many<String> sink = Sinks.many().multicast().onBackpressureBuffer();

		final CompletableFuture<String> resultFuture = new CompletableFuture<>();

		// Register before starting async work so late subscribers get buffered chunks
		registry.register(taskId, sink.asFlux(), resultFuture);

		// Start the A2A agent in the background
		CompletableFuture.runAsync(() -> {
			try {
				final CompiledGraph graph = remoteAgent.getAndCompileGraph();

				final var graphFlux = graph.graphResponseStream(
						Map.of("messages", List.of(new UserMessage(request.prompt()))),
						RunnableConfig.builder().build());

				final StringBuilder aggregator = new StringBuilder();

				graphFlux.doOnNext(response -> {
					if (response.isDone()) {
						return;
					}
					try {
						final NodeOutput output = response.getOutput().get();
						if (output instanceof StreamingOutput<?> streaming) {
							final String chunk = extractChunk(streaming);
							if (chunk != null && !chunk.isEmpty()) {
								aggregator.append(chunk);
								sink.tryEmitNext(chunk);
							}
						}
					}
					catch (Exception innerEx) {
						log.debug("Error extracting chunk from graph response", innerEx);
					}
				})
					.doOnError(error -> {
						log.warn("A2A graph streaming error for task {}: {}", taskId, error.getMessage());
						sink.tryEmitError(error);
						resultFuture.completeExceptionally(error);
					})
					.doOnComplete(() -> {
						sink.tryEmitComplete();
						resultFuture.complete(aggregator.toString());
					})
					.blockLast();

			}
			catch (Exception e) {
				log.warn("A2A agent execution failed for task {}: {}", taskId, e.getMessage());
				sink.tryEmitError(e);
				resultFuture.completeExceptionally(e);
			}
		});

		return buildResponse(taskId);
	}

	/**
	 * Exposes this function as a Spring AI {@link ToolCallback}.
	 * @return a configured {@link ToolCallback}
	 */
	public ToolCallback asToolCallback() {
		return FunctionToolCallback.builder(name, this).description(description).inputType(Request.class).build();
	}

	// -----------------------------------------------------------------------
	// private helpers
	// -----------------------------------------------------------------------

	private static String buildResponse(final String taskId) {
		return "{\"task_id\":\"" + taskId + "\",\"status\":\"running\","
				+ "\"message\":\"Task started. Use the corresponding get result tool to retrieve the result.\"}";
	}

	private static String extractChunk(final StreamingOutput<?> streaming) {
		final Message msg = streaming.message();
		if (msg instanceof AssistantMessage assistantMessage && !assistantMessage.hasToolCalls()) {
			return assistantMessage.getText();
		}
		// Fallback: deprecated chunk field
		@SuppressWarnings("deprecation")
		final String chunk = streaming.chunk();
		return chunk;
	}

	// -----------------------------------------------------------------------
	// Request record
	// -----------------------------------------------------------------------

	/**
	 * The request input type for this tool.
	 *
	 * @param prompt the task prompt to send to the A2A agent
	 */
	public record Request(
			@JsonProperty(required = true) @JsonPropertyDescription("The task prompt to send to the A2A agent") String prompt) {
	}

}

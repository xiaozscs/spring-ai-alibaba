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

import java.util.Objects;
import java.util.Optional;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.reactive.function.server.RequestPredicates;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Flux;

/**
 * Spring configuration that exposes an SSE endpoint for streaming A2A task progress.
 *
 * <p>
 * Clients (browsers, dashboards) subscribe to
 * {@code GET /a2a/tasks/{taskId}/stream} to receive real-time streaming chunks of the
 * A2A agent's progress as Server-Sent Events.
 *
 * <p>
 * Register as a bean in your Spring Boot application.
 *
 * @author Spring AI Alibaba
 */
@Configuration
public class TaskStreamController {

	private final AsyncTaskRegistry registry;

	/**
	 * Creates a controller backed by the given {@link AsyncTaskRegistry}.
	 * @param registry the registry holding in-flight task entries; must not be
	 * {@code null}
	 * @throws NullPointerException if {@code registry} is {@code null}
	 */
	public TaskStreamController(final AsyncTaskRegistry registry) {
		this.registry = Objects.requireNonNull(registry, "registry must not be null");
	}

	/**
	 * Returns a {@link RouterFunction} that maps
	 * {@code GET /a2a/tasks/{taskId}/stream} to an SSE streaming endpoint.
	 *
	 * <p>
	 * Endpoint behaviour:
	 * <ul>
	 * <li>If the task ID is not found in the registry → {@code 404 Not Found}.</li>
	 * <li>If the task is found → streams each chunk from
	 * {@link AsyncTaskRegistry.TaskEntry#chunkFlux()} as an SSE {@code data:} event.</li>
	 * <li>If the flux errors → emits a final SSE event with event type {@code error} and
	 * {@code data: ERROR: <message>}, then completes the stream.</li>
	 * </ul>
	 *
	 * @return the router function for the SSE endpoint
	 */
	@Bean
	public RouterFunction<ServerResponse> taskStreamRoutes() {
		return RouterFunctions.route(RequestPredicates.GET("/a2a/tasks/{taskId}/stream"), request -> {
			final String taskId = request.pathVariable("taskId");
			final Optional<AsyncTaskRegistry.TaskEntry> entry = registry.get(taskId);

			if (entry.isEmpty()) {
				return ServerResponse.notFound().build();
			}

			final Flux<ServerSentEvent<String>> sseFlux = entry.get()
				.chunkFlux()
				.map(chunk -> ServerSentEvent.<String>builder().data(chunk).build())
				.onErrorResume(e -> {
					final String msg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
					return Flux.just(ServerSentEvent.<String>builder().event("error").data("ERROR: " + msg).build());
				});

			return ServerResponse.ok()
				.contentType(MediaType.TEXT_EVENT_STREAM)
				.body(sseFlux, new ParameterizedTypeReference<ServerSentEvent<String>>() {
				});
		});
	}

}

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

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Flux;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for {@link TaskStreamController}.
 *
 * <p>
 * Uses {@link WebTestClient#bindToRouterFunction(RouterFunction)} so no running server is
 * required.
 */
class TaskStreamControllerTest {

	private AsyncTaskRegistry registry;

	private WebTestClient client;

	@BeforeEach
	void setUp() {
		registry = new AsyncTaskRegistry();
		TaskStreamController controller = new TaskStreamController(registry);
		RouterFunction<ServerResponse> routes = controller.taskStreamRoutes();
		client = WebTestClient.bindToRouterFunction(routes)
			.configureClient()
			.responseTimeout(Duration.ofSeconds(5))
			.build();
	}

	// -----------------------------------------------------------------------
	// 404 for unknown taskId
	// -----------------------------------------------------------------------

	@Test
	void unknownTaskIdReturns404() {
		client.get()
			.uri("/a2a/tasks/no-such-task/stream")
			.exchange()
			.expectStatus()
			.isNotFound();
	}

	// -----------------------------------------------------------------------
	// SSE chunks streamed for known taskId
	// -----------------------------------------------------------------------

	@Test
	void knownTaskIdStreamsChunksAsSseEvents() {
		Flux<String> chunks = Flux.just("chunk1", "chunk2", "chunk3");
		CompletableFuture<String> future = new CompletableFuture<>();
		registry.register("task-sse-ok", chunks, future);

		// Collect the raw SSE body and verify data lines
		String body = client.get()
			.uri("/a2a/tasks/task-sse-ok/stream")
			.accept(MediaType.TEXT_EVENT_STREAM)
			.exchange()
			.expectStatus()
			.isOk()
			.expectHeader()
			.contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM)
			.returnResult(String.class)
			.getResponseBody()
			.collectList()
			.block(Duration.ofSeconds(5))
			.toString();

		assertThat(body).contains("chunk1");
		assertThat(body).contains("chunk2");
		assertThat(body).contains("chunk3");
	}

	// -----------------------------------------------------------------------
	// Error in flux emits ERROR SSE event
	// -----------------------------------------------------------------------

	@Test
	void errorInFluxEmitsErrorSseEvent() {
		Flux<String> errorFlux = Flux.concat(Flux.just("partial"), Flux.error(new RuntimeException("boom")));
		CompletableFuture<String> future = new CompletableFuture<>();
		registry.register("task-sse-error", errorFlux, future);

		List<String> events = client.get()
			.uri("/a2a/tasks/task-sse-error/stream")
			.accept(MediaType.TEXT_EVENT_STREAM)
			.exchange()
			.expectStatus()
			.isOk()
			.returnResult(String.class)
			.getResponseBody()
			.collectList()
			.block(Duration.ofSeconds(5));

		assertThat(events).isNotNull();
		String allEvents = events.toString();
		assertThat(allEvents).contains("partial");
		assertThat(allEvents).contains("ERROR: boom");
	}

	// -----------------------------------------------------------------------
	// Completed flux ends SSE stream naturally
	// -----------------------------------------------------------------------

	@Test
	void completedFluxEndsTheSseStream() {
		Flux<String> completingFlux = Flux.just("done");
		CompletableFuture<String> future = CompletableFuture.completedFuture("result");
		registry.register("task-sse-complete", completingFlux, future);

		List<String> events = client.get()
			.uri("/a2a/tasks/task-sse-complete/stream")
			.accept(MediaType.TEXT_EVENT_STREAM)
			.exchange()
			.expectStatus()
			.isOk()
			.returnResult(String.class)
			.getResponseBody()
			.collectList()
			.block(Duration.ofSeconds(5));

		assertThat(events).isNotNull();
		assertThat(events.toString()).contains("done");
	}

}

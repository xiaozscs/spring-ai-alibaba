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

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import reactor.core.publisher.Flux;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/**
 * Unit tests for {@link GetTaskResultTool}.
 *
 * <p>
 * These tests verify that: 1. Constructor validates arguments (non-null) 2. apply()
 * validates taskId is non-empty 3. apply() blocks and returns the result when available
 * 4. apply() returns "Error: ..." for unknown task IDs 5. apply() returns "Error: ..." on
 * timeout 6. Default timeout is 5 minutes (tested structurally) 7. asToolCallback()
 * returns a valid ToolCallback
 */
class GetTaskResultToolTest {

	private AsyncTaskRegistry registry;

	private ToolContext toolContext;

	@BeforeEach
	void setUp() {
		registry = new AsyncTaskRegistry(Duration.ofMinutes(5));
		toolContext = mock(ToolContext.class);
	}

	@AfterEach
	void tearDown() {
		registry.close();
	}

	@Test
	void constructor_rejectsNullName() {
		assertThatThrownBy(() -> new GetTaskResultTool(null, "desc", registry, Duration.ofMinutes(5)))
			.isInstanceOf(NullPointerException.class);
	}

	@Test
	void constructor_rejectsNullDescription() {
		assertThatThrownBy(() -> new GetTaskResultTool("name", null, registry, Duration.ofMinutes(5)))
			.isInstanceOf(NullPointerException.class);
	}

	@Test
	void constructor_rejectsNullRegistry() {
		assertThatThrownBy(() -> new GetTaskResultTool("name", "desc", null, Duration.ofMinutes(5)))
			.isInstanceOf(NullPointerException.class);
	}

	@Test
	void constructor_rejectsNullTimeout() {
		assertThatThrownBy(() -> new GetTaskResultTool("name", "desc", registry, null))
			.isInstanceOf(NullPointerException.class);
	}

	@Test
	void apply_rejectsNullTaskId() {
		GetTaskResultTool tool = new GetTaskResultTool("get_result", "desc", registry, Duration.ofMinutes(5));
		GetTaskResultTool.Request request = new GetTaskResultTool.Request(null);

		assertThatThrownBy(() -> tool.apply(request, toolContext)).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void apply_rejectsEmptyTaskId() {
		GetTaskResultTool tool = new GetTaskResultTool("get_result", "desc", registry, Duration.ofMinutes(5));
		GetTaskResultTool.Request request = new GetTaskResultTool.Request("   ");

		assertThatThrownBy(() -> tool.apply(request, toolContext)).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void apply_returnsResultWhenFutureIsAlreadyComplete() {
		// Pre-register a completed task
		CompletableFuture<String> future = CompletableFuture.completedFuture("agent result text");
		registry.register("task_123", Flux.empty(), future);

		GetTaskResultTool tool = new GetTaskResultTool("get_result", "desc", registry, Duration.ofMinutes(1));
		GetTaskResultTool.Request request = new GetTaskResultTool.Request("task_123");

		String result = tool.apply(request, toolContext);

		assertThat(result).isEqualTo("agent result text");
	}

	@Test
	void apply_blocksUntilFutureCompletes() throws Exception {
		CompletableFuture<String> future = new CompletableFuture<>();
		registry.register("task_456", Flux.empty(), future);

		// Complete the future from another thread after a short delay
		CompletableFuture.runAsync(() -> {
			try {
				Thread.sleep(200);
				future.complete("delayed result");
			}
			catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		});

		GetTaskResultTool tool = new GetTaskResultTool("get_result", "desc", registry, Duration.ofSeconds(5));
		GetTaskResultTool.Request request = new GetTaskResultTool.Request("task_456");

		String result = tool.apply(request, toolContext);

		assertThat(result).isEqualTo("delayed result");
	}

	@Test
	void apply_returnsErrorStringForUnknownTaskId() {
		GetTaskResultTool tool = new GetTaskResultTool("get_result", "desc", registry, Duration.ofSeconds(1));
		GetTaskResultTool.Request request = new GetTaskResultTool.Request("unknown_task_xyz");

		String result = tool.apply(request, toolContext);

		assertThat(result).startsWith("Error:");
	}

	@Test
	void apply_returnsErrorStringOnTimeout() {
		// Register a task that never completes
		CompletableFuture<String> future = new CompletableFuture<>();
		registry.register("task_timeout", Flux.never(), future);

		// Use a very short timeout
		GetTaskResultTool tool = new GetTaskResultTool("get_result", "desc", registry, Duration.ofMillis(100));
		GetTaskResultTool.Request request = new GetTaskResultTool.Request("task_timeout");

		String result = tool.apply(request, toolContext);

		assertThat(result).startsWith("Error:");
	}

	@Test
	void apply_returnsErrorStringWhenFutureCompletesExceptionally() {
		CompletableFuture<String> future = new CompletableFuture<>();
		future.completeExceptionally(new RuntimeException("agent error"));
		registry.register("task_err", Flux.empty(), future);

		GetTaskResultTool tool = new GetTaskResultTool("get_result", "desc", registry, Duration.ofSeconds(5));
		GetTaskResultTool.Request request = new GetTaskResultTool.Request("task_err");

		String result = tool.apply(request, toolContext);

		// AsyncTaskRegistry returns "Error: <message>" for exceptional completion
		assertThat(result).startsWith("Error:");
	}

	@Test
	void asToolCallback_returnsNonNullToolCallback() {
		GetTaskResultTool tool = new GetTaskResultTool("get_result", "Get the result", registry,
				Duration.ofMinutes(5));
		ToolCallback callback = tool.asToolCallback();

		assertThat(callback).isNotNull();
		assertThat(callback.getToolDefinition().name()).isEqualTo("get_result");
		assertThat(callback.getToolDefinition().description()).isEqualTo("Get the result");
	}

	@Test
	void defaultTimeoutConstructor_usesDefaultTimeout() {
		// The 3-arg constructor (name, desc, registry) uses 5-minute default timeout
		GetTaskResultTool tool = new GetTaskResultTool("get_result", "desc", registry);

		// Structural test: tool can be constructed and apply works
		CompletableFuture<String> future = CompletableFuture.completedFuture("ok");
		registry.register("task_default", Flux.empty(), future);

		GetTaskResultTool.Request request = new GetTaskResultTool.Request("task_default");
		String result = tool.apply(request, toolContext);

		assertThat(result).isEqualTo("ok");
	}

}

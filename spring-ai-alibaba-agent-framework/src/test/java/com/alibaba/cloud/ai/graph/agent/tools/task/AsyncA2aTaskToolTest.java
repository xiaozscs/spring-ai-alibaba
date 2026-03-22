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
import com.alibaba.cloud.ai.graph.GraphResponse;
import com.alibaba.cloud.ai.graph.NodeOutput;
import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.RunnableConfig;
import com.alibaba.cloud.ai.graph.agent.a2a.A2aRemoteAgent;
import com.alibaba.cloud.ai.graph.streaming.StreamingOutput;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import reactor.core.publisher.Flux;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link AsyncA2aTaskTool}.
 *
 * <p>
 * These tests verify that the tool: 1. Validates constructor arguments 2. Validates
 * request prompt 3. Returns immediately with a task ID and "running" status 4. Registers
 * the task in the registry 5. Completes the result future with aggregated output 6.
 * Exposes a valid {@link ToolCallback}
 */
class AsyncA2aTaskToolTest {

	private A2aRemoteAgent remoteAgent;

	private AsyncTaskRegistry registry;

	private CompiledGraph compiledGraph;

	private ToolContext toolContext;

	@BeforeEach
	void setUp() {
		remoteAgent = mock(A2aRemoteAgent.class);
		compiledGraph = mock(CompiledGraph.class);
		registry = new AsyncTaskRegistry(Duration.ofMinutes(5));
		toolContext = mock(ToolContext.class);

		when(remoteAgent.getAndCompileGraph()).thenReturn(compiledGraph);
	}

	@Test
	void constructor_rejectsNullName() {
		assertThatThrownBy(() -> new AsyncA2aTaskTool(null, "desc", remoteAgent, registry))
			.isInstanceOf(NullPointerException.class);
	}

	@Test
	void constructor_rejectsNullDescription() {
		assertThatThrownBy(() -> new AsyncA2aTaskTool("name", null, remoteAgent, registry))
			.isInstanceOf(NullPointerException.class);
	}

	@Test
	void constructor_rejectsNullRemoteAgent() {
		assertThatThrownBy(() -> new AsyncA2aTaskTool("name", "desc", null, registry))
			.isInstanceOf(NullPointerException.class);
	}

	@Test
	void constructor_rejectsNullRegistry() {
		assertThatThrownBy(() -> new AsyncA2aTaskTool("name", "desc", remoteAgent, null))
			.isInstanceOf(NullPointerException.class);
	}

	@Test
	void apply_rejectsNullPrompt() {
		AsyncA2aTaskTool tool = new AsyncA2aTaskTool("start_task", "desc", remoteAgent, registry);
		AsyncA2aTaskTool.Request request = new AsyncA2aTaskTool.Request(null);

		assertThatThrownBy(() -> tool.apply(request, toolContext)).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void apply_rejectsEmptyPrompt() {
		AsyncA2aTaskTool tool = new AsyncA2aTaskTool("start_task", "desc", remoteAgent, registry);
		AsyncA2aTaskTool.Request request = new AsyncA2aTaskTool.Request("   ");

		assertThatThrownBy(() -> tool.apply(request, toolContext)).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void apply_returnsJsonWithTaskIdAndRunningStatus() {
		// Arrange: graph that emits a single empty NodeOutput and completes
		when(compiledGraph.graphResponseStream(any(Map.class), any(RunnableConfig.class)))
			.thenReturn(Flux.empty());

		AsyncA2aTaskTool tool = new AsyncA2aTaskTool("start_task", "Start a task", remoteAgent, registry);
		AsyncA2aTaskTool.Request request = new AsyncA2aTaskTool.Request("Do something");

		// Act
		String result = tool.apply(request, toolContext);

		// Assert: returned JSON has task_id and status=running
		assertThat(result).contains("task_id");
		assertThat(result).contains("running");
	}

	@Test
	void apply_returnsImmediatelyBeforeAgentCompletes() {
		// Arrange: graph that never completes (infinite delay)
		when(compiledGraph.graphResponseStream(any(Map.class), any(RunnableConfig.class)))
			.thenReturn(Flux.never());

		AsyncA2aTaskTool tool = new AsyncA2aTaskTool("start_task", "Start a task", remoteAgent, registry);
		AsyncA2aTaskTool.Request request = new AsyncA2aTaskTool.Request("A long running task");

		long start = System.currentTimeMillis();
		String result = tool.apply(request, toolContext);
		long elapsed = System.currentTimeMillis() - start;

		// Should return in well under 1 second (not waiting for agent)
		assertThat(elapsed).isLessThan(1000L);
		assertThat(result).contains("running");
	}

	@Test
	void apply_registersTaskInRegistry() {
		when(compiledGraph.graphResponseStream(any(Map.class), any(RunnableConfig.class)))
			.thenReturn(Flux.empty());

		AsyncA2aTaskTool tool = new AsyncA2aTaskTool("start_task", "Start a task", remoteAgent, registry);
		AsyncA2aTaskTool.Request request = new AsyncA2aTaskTool.Request("Test prompt");

		String result = tool.apply(request, toolContext);

		// Extract task ID from the JSON result
		String taskId = extractTaskId(result);
		assertThat(taskId).isNotEmpty();

		// The task should be registered in the registry
		assertThat(registry.get(taskId)).isPresent();
	}

	@Test
	void apply_completesResultFutureWithAggregatedText() throws Exception {
		// Arrange: a graph that emits streaming NodeOutput with text
		OverAllState state = mock(OverAllState.class);
		StreamingOutput<Object> chunk1 = new StreamingOutput<>(
				new org.springframework.ai.chat.messages.AssistantMessage("Hello "), null, "A2aNode", "test-agent",
				state);
		StreamingOutput<Object> chunk2 = new StreamingOutput<>(
				new org.springframework.ai.chat.messages.AssistantMessage("World"), null, "A2aNode", "test-agent",
				state);

		NodeOutput finalOutput = NodeOutput.of("__END__", "test-agent", state, null);

		when(compiledGraph.graphResponseStream(any(Map.class), any(RunnableConfig.class)))
			.thenReturn(Flux.just(GraphResponse.of(chunk1), GraphResponse.of(chunk2), GraphResponse.done(finalOutput)));

		AsyncA2aTaskTool tool = new AsyncA2aTaskTool("start_task", "Start a task", remoteAgent, registry);
		AsyncA2aTaskTool.Request request = new AsyncA2aTaskTool.Request("Test prompt");

		String result = tool.apply(request, toolContext);
		String taskId = extractTaskId(result);

		// Wait for the async work to complete (up to 5 seconds)
		String taskResult = registry.awaitResult(taskId, Duration.ofSeconds(5));

		assertThat(taskResult).isNotNull();
		// Result should contain the streamed text
		assertThat(taskResult).contains("Hello").contains("World");
	}

	@Test
	void apply_completesResultFutureEvenWhenGraphEmitsEmpty() throws Exception {
		// Graph with no streaming output — result future should complete
		NodeOutput finalOutput = mock(NodeOutput.class);
		when(finalOutput.isEND()).thenReturn(true);

		when(compiledGraph.graphResponseStream(any(Map.class), any(RunnableConfig.class)))
			.thenReturn(Flux.just(GraphResponse.done()));

		AsyncA2aTaskTool tool = new AsyncA2aTaskTool("start_task", "Start a task", remoteAgent, registry);
		AsyncA2aTaskTool.Request request = new AsyncA2aTaskTool.Request("Test prompt");

		String result = tool.apply(request, toolContext);
		String taskId = extractTaskId(result);

		// Should complete (possibly with empty string) rather than timeout
		String taskResult = registry.awaitResult(taskId, Duration.ofSeconds(5));
		assertThat(taskResult).isNotNull();
	}

	@Test
	void apply_completesResultFutureExceptionallyWhenGraphErrors() throws Exception {
		RuntimeException agentError = new RuntimeException("Agent failed");
		when(compiledGraph.graphResponseStream(any(Map.class), any(RunnableConfig.class)))
			.thenReturn(Flux.error(agentError));

		AsyncA2aTaskTool tool = new AsyncA2aTaskTool("start_task", "Start a task", remoteAgent, registry);
		AsyncA2aTaskTool.Request request = new AsyncA2aTaskTool.Request("Test prompt");

		String result = tool.apply(request, toolContext);
		String taskId = extractTaskId(result);

		// awaitResult returns "Error: ..." when future completes exceptionally
		String taskResult = registry.awaitResult(taskId, Duration.ofSeconds(5));
		assertThat(taskResult).startsWith("Error:");
	}

	@Test
	void asToolCallback_returnsNonNullToolCallback() {
		AsyncA2aTaskTool tool = new AsyncA2aTaskTool("start_task", "Start a task", remoteAgent, registry);
		ToolCallback callback = tool.asToolCallback();

		assertThat(callback).isNotNull();
		assertThat(callback.getToolDefinition().name()).isEqualTo("start_task");
		assertThat(callback.getToolDefinition().description()).isEqualTo("Start a task");
	}

	// -----------------------------------------------------------------------
	// helpers
	// -----------------------------------------------------------------------

	/**
	 * Extracts the value of "task_id" from a JSON string like
	 * {@code {"task_id":"task_abc","status":"running",...}}
	 */
	private static String extractTaskId(String json) {
		// Simple extraction without pulling in a JSON library in test utility code
		int idx = json.indexOf("\"task_id\"");
		if (idx < 0) {
			return "";
		}
		int colon = json.indexOf(':', idx);
		int start = json.indexOf('"', colon) + 1;
		int end = json.indexOf('"', start);
		return json.substring(start, end);
	}

}

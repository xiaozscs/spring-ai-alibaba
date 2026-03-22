/*
 * Copyright 2024-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.alibaba.cloud.ai.graph.agent.node;

import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.RunnableConfig;
import com.alibaba.cloud.ai.graph.agent.tool.AsyncToolCallback;
import com.alibaba.cloud.ai.graph.agent.tool.StreamingToolCallback;
import com.alibaba.cloud.ai.graph.agent.tool.ToolStreamingChunkEvent;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.execution.DefaultToolExecutionExceptionProcessor;
import org.springframework.context.ApplicationEventPublisher;
import reactor.core.publisher.Flux;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * Tests for streaming tool support in AgentToolNode.
 *
 * <p>
 * Verifies that {@link StreamingToolCallback} is correctly detected and routed
 * to {@code executeStreamingTool()} instead of {@code executeAsyncTool()}, that
 * streaming chunks are accumulated and returned as the final result, and that
 * {@link ToolStreamingChunkEvent} events are published via
 * {@link ApplicationEventPublisher}.
 * </p>
 *
 * @author disaster
 * @since 1.0.0
 * @see StreamingToolCallback
 * @see ToolStreamingChunkEvent
 */
@DisplayName("AgentToolNode Streaming Tests")
class AgentToolNodeStreamingTest {

	private AgentToolNode.Builder baseBuilder;

	@BeforeEach
	void setUp() {
		baseBuilder = AgentToolNode.builder()
			.agentName("test-agent")
			.toolExecutionTimeout(Duration.ofSeconds(5))
			.toolExecutionExceptionProcessor(
					DefaultToolExecutionExceptionProcessor.builder().alwaysThrow(false).build());
	}

	@Nested
	@DisplayName("Streaming Routing Tests")
	class StreamingRoutingTests {

		@Test
		@DisplayName("StreamingToolCallback should be routed to executeStreamingTool, not executeAsyncTool")
		void streamingToolCallback_shouldBeRoutedToStreamingExecution() throws Exception {
			// Given - a streaming tool that records which method was called
			AtomicBoolean streamingCalled = new AtomicBoolean(false);
			AtomicBoolean asyncCalled = new AtomicBoolean(false);

			StreamingToolCallback streamingTool = new StreamingToolCallback() {
				@Override
				public ToolDefinition getToolDefinition() {
					return ToolDefinition.builder()
						.name("streamingTool")
						.description("Streaming test tool")
						.inputSchema("{}")
						.build();
				}

				@Override
				public Flux<String> callStreaming(String arguments, ToolContext context) {
					streamingCalled.set(true);
					return Flux.just("chunk1", "chunk2");
				}

				@Override
				public CompletableFuture<String> callAsync(String arguments, ToolContext context) {
					asyncCalled.set(true);
					return CompletableFuture.completedFuture("async-result");
				}

				@Override
				public String call(String toolInput) {
					return "sync-result";
				}
			};

			AgentToolNode node = baseBuilder.toolCallbacks(List.of(streamingTool)).build();

			AssistantMessage assistantMessage = createAssistantMessageWithToolCalls(
					createToolCall("call-1", "streamingTool", "{}"));
			OverAllState state = createStateWithMessages(assistantMessage);
			RunnableConfig config = RunnableConfig.builder().build();

			// When
			Map<String, Object> result = node.apply(state, config);

			// Then - streaming path should be called, not async
			assertTrue(streamingCalled.get(), "callStreaming should have been called");
			assertFalse(asyncCalled.get(), "callAsync should NOT have been called");
		}

		@Test
		@DisplayName("Regular AsyncToolCallback should still go through executeAsyncTool")
		void regularAsyncToolCallback_shouldStillGoThroughAsyncExecution() throws Exception {
			// Given
			AtomicBoolean asyncCalled = new AtomicBoolean(false);

			AsyncToolCallback asyncTool = new AsyncToolCallback() {
				@Override
				public ToolDefinition getToolDefinition() {
					return ToolDefinition.builder()
						.name("asyncTool")
						.description("Async test tool")
						.inputSchema("{}")
						.build();
				}

				@Override
				public CompletableFuture<String> callAsync(String arguments, ToolContext context) {
					asyncCalled.set(true);
					return CompletableFuture.completedFuture("async-result");
				}

				@Override
				public String call(String toolInput) {
					return "sync-result";
				}
			};

			AgentToolNode node = baseBuilder.toolCallbacks(List.of(asyncTool)).build();

			AssistantMessage assistantMessage = createAssistantMessageWithToolCalls(
					createToolCall("call-1", "asyncTool", "{}"));
			OverAllState state = createStateWithMessages(assistantMessage);
			RunnableConfig config = RunnableConfig.builder().build();

			// When
			node.apply(state, config);

			// Then
			assertTrue(asyncCalled.get(), "callAsync should have been called for regular AsyncToolCallback");
		}

	}

	@Nested
	@DisplayName("Chunk Accumulation Tests")
	class ChunkAccumulationTests {

		@Test
		@DisplayName("Streaming chunks should be accumulated and returned as the final result")
		void streamingChunks_shouldBeAccumulated_andReturnedAsFinalResult() throws Exception {
			// Given
			StreamingToolCallback streamingTool = createStreamingTool("accumTool",
					Flux.just("Hello ", "World", "!"));

			AgentToolNode node = baseBuilder.toolCallbacks(List.of(streamingTool)).build();

			AssistantMessage assistantMessage = createAssistantMessageWithToolCalls(
					createToolCall("call-1", "accumTool", "{}"));
			OverAllState state = createStateWithMessages(assistantMessage);
			RunnableConfig config = RunnableConfig.builder().build();

			// When
			Map<String, Object> result = node.apply(state, config);

			// Then
			ToolResponseMessage responseMessage = (ToolResponseMessage) result.get("messages");
			assertNotNull(responseMessage);
			assertEquals(1, responseMessage.getResponses().size());
			assertEquals("Hello World!", responseMessage.getResponses().get(0).responseData());
		}

		@Test
		@DisplayName("Empty streaming flux should return empty string")
		void emptyStreamingFlux_shouldReturnEmptyString() throws Exception {
			// Given
			StreamingToolCallback streamingTool = createStreamingTool("emptyTool", Flux.empty());

			AgentToolNode node = baseBuilder.toolCallbacks(List.of(streamingTool)).build();

			AssistantMessage assistantMessage = createAssistantMessageWithToolCalls(
					createToolCall("call-1", "emptyTool", "{}"));
			OverAllState state = createStateWithMessages(assistantMessage);
			RunnableConfig config = RunnableConfig.builder().build();

			// When
			Map<String, Object> result = node.apply(state, config);

			// Then
			ToolResponseMessage responseMessage = (ToolResponseMessage) result.get("messages");
			assertNotNull(responseMessage);
			assertEquals("", responseMessage.getResponses().get(0).responseData());
		}

	}

	@Nested
	@DisplayName("Event Publishing Tests")
	class EventPublishingTests {

		@Test
		@DisplayName("Each chunk should trigger a ToolStreamingChunkEvent when eventPublisher is provided")
		void eachChunk_shouldTriggerEvent_whenEventPublisherProvided() throws Exception {
			// Given
			ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);

			StreamingToolCallback streamingTool = createStreamingTool("eventTool",
					Flux.just("chunk1", "chunk2", "chunk3"));

			AgentToolNode node = baseBuilder
				.eventPublisher(publisher)
				.toolCallbacks(List.of(streamingTool))
				.build();

			AssistantMessage assistantMessage = createAssistantMessageWithToolCalls(
					createToolCall("call-1", "eventTool", "{}"));
			OverAllState state = createStateWithMessages(assistantMessage);
			RunnableConfig config = RunnableConfig.builder().build();

			// When
			node.apply(state, config);

			// Then - verify 3 events published
			ArgumentCaptor<ToolStreamingChunkEvent> captor = ArgumentCaptor.forClass(ToolStreamingChunkEvent.class);
			verify(publisher, times(3)).publishEvent(captor.capture());

			List<ToolStreamingChunkEvent> events = captor.getAllValues();
			assertEquals("chunk1", events.get(0).getChunkText());
			assertEquals("chunk2", events.get(1).getChunkText());
			assertEquals("chunk3", events.get(2).getChunkText());

			// Verify toolCallId and agentName
			for (ToolStreamingChunkEvent event : events) {
				assertEquals("call-1", event.getToolCallId());
				assertEquals("test-agent", event.getAgentName());
			}
		}

		@Test
		@DisplayName("No events should be published when eventPublisher is null (no NPE)")
		void noEvents_shouldBePublished_whenEventPublisherIsNull() throws Exception {
			// Given - no eventPublisher set (null by default)
			StreamingToolCallback streamingTool = createStreamingTool("noEventTool",
					Flux.just("chunk1", "chunk2"));

			AgentToolNode node = baseBuilder
				.toolCallbacks(List.of(streamingTool))
				.build();

			AssistantMessage assistantMessage = createAssistantMessageWithToolCalls(
					createToolCall("call-1", "noEventTool", "{}"));
			OverAllState state = createStateWithMessages(assistantMessage);
			RunnableConfig config = RunnableConfig.builder().build();

			// When - should not throw NPE
			Map<String, Object> result = node.apply(state, config);

			// Then - result should still be accumulated correctly
			ToolResponseMessage responseMessage = (ToolResponseMessage) result.get("messages");
			assertNotNull(responseMessage);
			assertEquals("chunk1chunk2", responseMessage.getResponses().get(0).responseData());
		}

	}

	@Nested
	@DisplayName("Error Handling Tests")
	class ErrorHandlingTests {

		@Test
		@DisplayName("Error from streaming flux should return an error ToolCallResponse")
		void errorFromStreamingFlux_shouldReturnErrorResponse() throws Exception {
			// Given
			StreamingToolCallback errorTool = new StreamingToolCallback() {
				@Override
				public ToolDefinition getToolDefinition() {
					return ToolDefinition.builder()
						.name("errorTool")
						.description("Error streaming tool")
						.inputSchema("{}")
						.build();
				}

				@Override
				public Flux<String> callStreaming(String arguments, ToolContext context) {
					return Flux.concat(
						Flux.just("partial-"),
						Flux.error(new RuntimeException("Streaming failed"))
					);
				}

				@Override
				public String call(String toolInput) {
					return "sync-result";
				}
			};

			AgentToolNode node = baseBuilder.toolCallbacks(List.of(errorTool)).build();

			AssistantMessage assistantMessage = createAssistantMessageWithToolCalls(
					createToolCall("call-1", "errorTool", "{}"));
			OverAllState state = createStateWithMessages(assistantMessage);
			RunnableConfig config = RunnableConfig.builder().build();

			// When
			Map<String, Object> result = node.apply(state, config);

			// Then - should contain error response
			ToolResponseMessage responseMessage = (ToolResponseMessage) result.get("messages");
			assertNotNull(responseMessage);
			String responseData = responseMessage.getResponses().get(0).responseData();
			assertTrue(responseData.contains("Error"), "Response should contain error: " + responseData);
			assertTrue(responseData.contains("Streaming failed"), "Response should contain error message: " + responseData);
		}

		@Test
		@DisplayName("Timeout should return an error response")
		void timeout_shouldReturnErrorResponse() throws Exception {
			// Given - a streaming tool with very short timeout that emits slowly
			StreamingToolCallback slowTool = new StreamingToolCallback() {
				@Override
				public ToolDefinition getToolDefinition() {
					return ToolDefinition.builder()
						.name("slowTool")
						.description("Slow streaming tool")
						.inputSchema("{}")
						.build();
				}

				@Override
				public Flux<String> callStreaming(String arguments, ToolContext context) {
					return Flux.create(sink -> {
						// Emit one chunk, then never complete (simulates hang)
						sink.next("started...");
						// Never calls sink.complete() — will time out
					});
				}

				@Override
				public Duration getTimeout() {
					return Duration.ofMillis(100); // Very short timeout
				}

				@Override
				public String call(String toolInput) {
					return "sync-result";
				}
			};

			AgentToolNode node = baseBuilder.toolCallbacks(List.of(slowTool)).build();

			AssistantMessage assistantMessage = createAssistantMessageWithToolCalls(
					createToolCall("call-1", "slowTool", "{}"));
			OverAllState state = createStateWithMessages(assistantMessage);
			RunnableConfig config = RunnableConfig.builder().build();

			// When
			Map<String, Object> result = node.apply(state, config);

			// Then
			ToolResponseMessage responseMessage = (ToolResponseMessage) result.get("messages");
			assertNotNull(responseMessage);
			String responseData = responseMessage.getResponses().get(0).responseData();
			assertTrue(responseData.contains("Error"), "Response should contain error: " + responseData);
			assertTrue(responseData.contains("timed out"), "Response should indicate timeout: " + responseData);
		}

	}

	@Nested
	@DisplayName("Event Publisher with Error Tests")
	class EventPublisherWithErrorTests {

		@Test
		@DisplayName("Events should be published for chunks received before error")
		void events_shouldBePublished_forChunksBeforeError() throws Exception {
			// Given
			ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);

			StreamingToolCallback errorAfterChunksTool = new StreamingToolCallback() {
				@Override
				public ToolDefinition getToolDefinition() {
					return ToolDefinition.builder()
						.name("partialErrorTool")
						.description("Partial error streaming tool")
						.inputSchema("{}")
						.build();
				}

				@Override
				public Flux<String> callStreaming(String arguments, ToolContext context) {
					return Flux.concat(
						Flux.just("good1", "good2"),
						Flux.error(new RuntimeException("mid-stream failure"))
					);
				}

				@Override
				public String call(String toolInput) {
					return "sync-result";
				}
			};

			AgentToolNode node = baseBuilder
				.eventPublisher(publisher)
				.toolCallbacks(List.of(errorAfterChunksTool))
				.build();

			AssistantMessage assistantMessage = createAssistantMessageWithToolCalls(
					createToolCall("call-1", "partialErrorTool", "{}"));
			OverAllState state = createStateWithMessages(assistantMessage);
			RunnableConfig config = RunnableConfig.builder().build();

			// When
			node.apply(state, config);

			// Then - 2 events should have been published (for the 2 good chunks)
			verify(publisher, times(2)).publishEvent(any(ToolStreamingChunkEvent.class));
		}

	}

	// Helper methods

	private StreamingToolCallback createStreamingTool(String name, Flux<String> chunks) {
		return new StreamingToolCallback() {
			@Override
			public ToolDefinition getToolDefinition() {
				return ToolDefinition.builder()
					.name(name)
					.description("Streaming test tool " + name)
					.inputSchema("{}")
					.build();
			}

			@Override
			public Flux<String> callStreaming(String arguments, ToolContext context) {
				return chunks;
			}

			@Override
			public String call(String toolInput) {
				return callStreaming(toolInput, new ToolContext(Map.of()))
					.collect(java.util.stream.Collectors.joining())
					.block();
			}
		};
	}

	private AssistantMessage.ToolCall createToolCall(String id, String name, String arguments) {
		return new AssistantMessage.ToolCall(id, "function", name, arguments);
	}

	private AssistantMessage createAssistantMessageWithToolCalls(AssistantMessage.ToolCall... toolCalls) {
		return AssistantMessage.builder()
			.content("")
			.toolCalls(List.of(toolCalls))
			.build();
	}

	private OverAllState createStateWithMessages(Message... messages) {
		Map<String, Object> stateData = new HashMap<>();
		stateData.put("messages", new ArrayList<>(List.of(messages)));
		return new OverAllState(stateData);
	}

}

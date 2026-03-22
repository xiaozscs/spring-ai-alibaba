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
package com.alibaba.cloud.ai.graph.agent.tool;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.definition.ToolDefinition;
import reactor.core.publisher.Flux;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for StreamingToolCallback interface.
 *
 * <p>
 * Verifies that the streaming tool callback correctly accumulates chunks via the default
 * callAsync() implementation and properly propagates errors.
 * </p>
 *
 * @author disaster
 * @since 1.0.0
 */
@DisplayName("StreamingToolCallback Tests")
class StreamingToolCallbackTest {

	@Nested
	@DisplayName("Chunk Accumulation Tests")
	class ChunkAccumulationTests {

		@Test
		@DisplayName("callStreaming() chunks should accumulate correctly via default callAsync()")
		void callStreaming_shouldAccumulateChunks_viaDefaultCallAsync()
				throws ExecutionException, InterruptedException, TimeoutException {
			StreamingToolCallback callback = createChunkedCallback("Hello", " ", "World", "!");

			CompletableFuture<String> future = callback.callAsync("{}", new ToolContext(Map.of()));
			String result = future.get(5, TimeUnit.SECONDS);

			assertEquals("Hello World!", result);
		}

		@Test
		@DisplayName("single chunk should return that chunk as result")
		void singleChunk_shouldReturnAsResult() throws ExecutionException, InterruptedException, TimeoutException {
			StreamingToolCallback callback = createChunkedCallback("only-one-chunk");

			CompletableFuture<String> future = callback.callAsync("{}", new ToolContext(Map.of()));
			String result = future.get(5, TimeUnit.SECONDS);

			assertEquals("only-one-chunk", result);
		}

	}

	@Nested
	@DisplayName("Error Propagation Tests")
	class ErrorPropagationTests {

		@Test
		@DisplayName("error in streaming flux should propagate to CompletableFuture")
		void error_shouldPropagateToCompletableFuture() {
			RuntimeException expected = new RuntimeException("Stream failed");
			StreamingToolCallback callback = createErrorCallback(expected);

			CompletableFuture<String> future = callback.callAsync("{}", new ToolContext(Map.of()));

			ExecutionException ex = assertThrows(ExecutionException.class, () -> future.get(5, TimeUnit.SECONDS));
			assertInstanceOf(RuntimeException.class, ex.getCause());
			assertEquals("Stream failed", ex.getCause().getMessage());
		}

		@Test
		@DisplayName("error after some chunks should still propagate to CompletableFuture")
		void errorAfterChunks_shouldPropagate() {
			StreamingToolCallback callback = new TestStreamingToolCallback() {
				@Override
				public Flux<String> callStreaming(String arguments, ToolContext context) {
					return Flux.concat(Flux.just("partial", "-data"),
							Flux.error(new RuntimeException("Mid-stream failure")));
				}
			};

			CompletableFuture<String> future = callback.callAsync("{}", new ToolContext(Map.of()));

			ExecutionException ex = assertThrows(ExecutionException.class, () -> future.get(5, TimeUnit.SECONDS));
			assertInstanceOf(RuntimeException.class, ex.getCause());
			assertEquals("Mid-stream failure", ex.getCause().getMessage());
		}

	}

	@Nested
	@DisplayName("Empty Flux Tests")
	class EmptyFluxTests {

		@Test
		@DisplayName("empty flux should result in empty string from callAsync()")
		void emptyFlux_shouldReturnEmptyString() throws ExecutionException, InterruptedException, TimeoutException {
			StreamingToolCallback callback = new TestStreamingToolCallback() {
				@Override
				public Flux<String> callStreaming(String arguments, ToolContext context) {
					return Flux.empty();
				}
			};

			CompletableFuture<String> future = callback.callAsync("{}", new ToolContext(Map.of()));
			String result = future.get(5, TimeUnit.SECONDS);

			assertEquals("", result);
		}

	}

	@Nested
	@DisplayName("Inherited Behavior Tests")
	class InheritedBehaviorTests {

		@Test
		@DisplayName("call() should block and return accumulated result (inherited from AsyncToolCallback)")
		void call_shouldBlockAndReturnAccumulatedResult() {
			StreamingToolCallback callback = createChunkedCallback("streaming", "-", "result");

			String result = callback.call("{}", new ToolContext(Map.of()));

			assertEquals("streaming-result", result);
		}

		@Test
		@DisplayName("isAsync() should return true (inherited from AsyncToolCallback)")
		void isAsync_shouldReturnTrue() {
			StreamingToolCallback callback = createChunkedCallback("test");

			assertTrue(callback.isAsync());
		}

	}

	// --- Helper methods and test implementations ---

	private StreamingToolCallback createChunkedCallback(String... chunks) {
		return new TestStreamingToolCallback() {
			@Override
			public Flux<String> callStreaming(String arguments, ToolContext context) {
				return Flux.fromArray(chunks);
			}
		};
	}

	private StreamingToolCallback createErrorCallback(RuntimeException error) {
		return new TestStreamingToolCallback() {
			@Override
			public Flux<String> callStreaming(String arguments, ToolContext context) {
				return Flux.error(error);
			}
		};
	}

	/**
	 * Base test implementation of StreamingToolCallback providing ToolDefinition and
	 * call(String) stubs.
	 */
	private abstract static class TestStreamingToolCallback implements StreamingToolCallback {

		@Override
		public ToolDefinition getToolDefinition() {
			return ToolDefinition.builder().name("testStreamingTool").description("A test streaming tool").build();
		}

		@Override
		public String call(String toolInput) {
			return call(toolInput, new ToolContext(Map.of()));
		}

	}

}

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

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.lang.NonNull;
import reactor.core.publisher.Flux;

import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

/**
 * Interface for streaming tool callbacks that emit results as a series of text chunks.
 *
 * <p>
 * Extends {@link AsyncToolCallback} to add streaming capability. The
 * {@link #callStreaming(String, ToolContext)} method returns a {@link Flux} of text
 * chunks, enabling real-time progress visibility for the user interface.
 * </p>
 *
 * <p>
 * The LLM receives the full accumulated text (via the inherited {@code call()} /
 * {@code callAsync()} path), while the streaming chunks serve as decorative UX output.
 * The default {@code callAsync()} implementation subscribes to the streaming flux,
 * accumulates all chunks into a single string, and completes the returned
 * {@link CompletableFuture}.
 * </p>
 *
 * <p>
 * Example usage:
 * </p>
 *
 * <pre>{@code
 * public class WebSearchTool implements StreamingToolCallback {
 *
 *     @Override
 *     public ToolDefinition getToolDefinition() {
 *         return ToolDefinition.builder()
 *             .name("webSearch")
 *             .description("Searches the web and streams results")
 *             .build();
 *     }
 *
 *     @Override
 *     public Flux<String> callStreaming(String arguments, ToolContext context) {
 *         return Flux.create(sink -> {
 *             // emit chunks as they become available
 *             sink.next("Searching for: " + arguments + "\n");
 *             sink.next("Found 3 results...\n");
 *             sink.next("Result 1: ...\n");
 *             sink.complete();
 *         });
 *     }
 *
 *     @Override
 *     public String call(String toolInput) {
 *         return call(toolInput, new ToolContext(Map.of()));
 *     }
 * }
 * }</pre>
 *
 * @author disaster
 * @since 1.0.0
 * @see AsyncToolCallback
 */
public interface StreamingToolCallback extends AsyncToolCallback {

	/**
	 * Executes the tool with the given arguments, returning a {@link Flux} of text
	 * chunks.
	 *
	 * <p>
	 * Each emitted element is a text chunk representing incremental progress. The chunks
	 * are intended for user-facing UX display, while the LLM receives the full
	 * accumulated text via {@code callAsync()} or {@code call()}.
	 * </p>
	 * @param arguments the tool arguments as JSON string
	 * @param context the tool execution context
	 * @return a non-null Flux emitting text chunks as they become available
	 */
	@NonNull
	Flux<String> callStreaming(String arguments, ToolContext context);

	/**
	 * Default async implementation that subscribes to {@link #callStreaming}, accumulates
	 * all emitted chunks into a single string, and completes the returned
	 * {@link CompletableFuture}.
	 *
	 * <p>
	 * Errors from the streaming flux are propagated by completing the future
	 * exceptionally.
	 * </p>
	 * @param arguments the tool arguments as JSON string
	 * @param context the tool execution context
	 * @return a CompletableFuture that completes with the accumulated result string
	 */
	@Override
	default CompletableFuture<String> callAsync(String arguments, ToolContext context) {
		CompletableFuture<String> future = new CompletableFuture<>();
		callStreaming(arguments, context).collect(Collectors.joining()).defaultIfEmpty("")
			.subscribe(future::complete, future::completeExceptionally);
		return future;
	}

}

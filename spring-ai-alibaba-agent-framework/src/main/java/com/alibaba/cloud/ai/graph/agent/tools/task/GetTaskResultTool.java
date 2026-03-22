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

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.util.Assert;

import java.time.Duration;
import java.util.Objects;
import java.util.function.BiFunction;

/**
 * An LLM-callable {@link ToolCallback} that blocks on
 * {@link AsyncTaskRegistry#awaitResult} and returns the final result string for a
 * previously started async task.
 *
 * <p>
 * This tool pairs with {@link AsyncA2aTaskTool}. The typical LLM usage pattern is:
 * <ol>
 * <li>Call the start-task tool → receive {@code {"task_id":"..."}} immediately.</li>
 * <li>Call <em>this</em> tool with that task ID → blocks until the agent finishes and
 * returns the result.</li>
 * </ol>
 *
 * @author Spring AI Alibaba
 */
public class GetTaskResultTool implements BiFunction<GetTaskResultTool.Request, ToolContext, String> {

	private static final Logger log = LoggerFactory.getLogger(GetTaskResultTool.class);

	/** Default timeout used by the convenience constructor. */
	private static final Duration DEFAULT_TIMEOUT = Duration.ofMinutes(5);

	private final String name;

	private final String description;

	private final AsyncTaskRegistry registry;

	private final Duration defaultTimeout;

	/**
	 * Creates a {@code GetTaskResultTool} with a 5-minute default timeout.
	 * @param name tool name exposed to the LLM
	 * @param description tool description exposed to the LLM
	 * @param registry the registry to look up tasks in
	 * @throws NullPointerException if any argument is {@code null}
	 */
	public GetTaskResultTool(final String name, final String description, final AsyncTaskRegistry registry) {
		this(name, description, registry, DEFAULT_TIMEOUT);
	}

	/**
	 * Creates a {@code GetTaskResultTool} with a custom default timeout.
	 * @param name tool name exposed to the LLM
	 * @param description tool description exposed to the LLM
	 * @param registry the registry to look up tasks in
	 * @param defaultTimeout maximum time to wait for a result
	 * @throws NullPointerException if any argument is {@code null}
	 */
	public GetTaskResultTool(final String name, final String description, final AsyncTaskRegistry registry,
			final Duration defaultTimeout) {
		this.name = Objects.requireNonNull(name, "name must not be null");
		this.description = Objects.requireNonNull(description, "description must not be null");
		this.registry = Objects.requireNonNull(registry, "registry must not be null");
		this.defaultTimeout = Objects.requireNonNull(defaultTimeout, "defaultTimeout must not be null");
	}

	@Override
	public String apply(final Request request, final ToolContext context) {
		Assert.hasText(request.taskId(), "Request taskId must not be null or empty");

		try {
			return registry.awaitResult(request.taskId(), defaultTimeout);
		}
		catch (Exception e) {
			log.warn("Failed to retrieve result for taskId {}: {}", request.taskId(), e.getMessage());
			return "Error: " + e.getMessage();
		}
	}

	/**
	 * Exposes this function as a Spring AI {@link ToolCallback}.
	 * @return a configured {@link ToolCallback}
	 */
	public ToolCallback asToolCallback() {
		return FunctionToolCallback.builder(name, this).description(description).inputType(Request.class).build();
	}

	// -----------------------------------------------------------------------
	// Request record
	// -----------------------------------------------------------------------

	/**
	 * The request input type for this tool.
	 *
	 * @param taskId the task ID returned by the start-task tool
	 */
	public record Request(
			@JsonProperty(required = true, value = "task_id") @JsonPropertyDescription("The task ID returned by the start task tool") String taskId) {
	}

}

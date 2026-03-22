/*
 * Copyright 2025-2026 the original author or authors.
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
package com.alibaba.cloud.ai.graph.agent.routing;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.util.Assert;

import java.util.function.Function;

/**
 * Lightweight descriptor for a sub-domain agent, used as a routing tool presented to the LLM.
 * When the LLM calls this tool, its name becomes the {@link RoutingDecision#selected()} value.
 * The actual sub-agent execution is dispatched by graph conditional edges, not tool execution.
 *
 * @author spring-ai-alibaba
 * @since 1.1.0
 */
public record SubAgentDescriptor(String name, String description) {

	public SubAgentDescriptor {
		Assert.hasText(name, "SubAgentDescriptor name must not be blank");
		Assert.hasText(description, "SubAgentDescriptor description must not be blank");
	}

	public static SubAgentDescriptor of(String name, String description) {
		return new SubAgentDescriptor(name, description);
	}

	/**
	 * Creates a {@link ToolCallback} for use by the routing LLM.
	 * The tool's sole purpose is to express the routing decision — the function body
	 * returns an acknowledgment string and is never actually called in the routing flow.
	 */
	public ToolCallback toRoutingToolCallback() {
		Function<RoutingInput, String> fn = input -> "Routing to " + name + ": " + input.prompt();
		return FunctionToolCallback.builder(name, fn)
				.description(description)
				.inputType(RoutingInput.class)
				.build();
	}

	/** Input schema for the routing tool call presented to the LLM. */
	public record RoutingInput(
			@JsonProperty(required = true)
			@JsonPropertyDescription("The prompt or task description to forward to the sub-domain agent")
			String prompt,

			@JsonProperty
			@JsonPropertyDescription("Optional reasoning explaining why this sub-domain was selected")
			String reasoning
	) {}
}

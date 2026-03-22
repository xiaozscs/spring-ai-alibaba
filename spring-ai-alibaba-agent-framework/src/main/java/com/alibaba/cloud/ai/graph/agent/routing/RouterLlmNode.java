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

import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.RunnableConfig;
import com.alibaba.cloud.ai.graph.action.NodeActionWithConfig;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.util.Assert;
import org.springframework.util.CollectionUtils;

import java.util.List;
import java.util.Map;

/**
 * A graph node that calls an LLM with routing tool descriptors and stores the
 * resulting {@link RoutingDecision} in {@link OverAllState} under
 * {@link RoutingDecision#STATE_KEY}.
 *
 * <p>The downstream conditional edges read {@link RoutingDecision#STATE_KEY}
 * to dispatch execution to the appropriate sub-domain agent node.
 *
 * @author spring-ai-alibaba
 * @since 1.1.0
 */
public class RouterLlmNode implements NodeActionWithConfig {

	private static final Logger logger = LoggerFactory.getLogger(RouterLlmNode.class);

	private static final String DEFAULT_SYSTEM_PROMPT =
			"You are a routing assistant. Based on the user request, call exactly one of the provided tools " +
			"to delegate the task to the correct sub-domain agent. " +
			"If the task is fully resolved and no further delegation is needed, do not call any tool.";

	private final ChatClient chatClient;
	private final List<SubAgentDescriptor> descriptors;
	private final String systemPrompt;
	private final String messagesKey;
	private final ObjectMapper objectMapper = new ObjectMapper();

	private RouterLlmNode(Builder builder) {
		Assert.notNull(builder.chatClientBuilder, "chatClientBuilder must not be null");
		Assert.notEmpty(builder.descriptors, "at least one SubAgentDescriptor is required");
		this.chatClient = builder.chatClientBuilder.build();
		this.descriptors = List.copyOf(builder.descriptors);
		this.systemPrompt = builder.systemPrompt != null ? builder.systemPrompt : DEFAULT_SYSTEM_PROMPT;
		this.messagesKey = builder.messagesKey != null ? builder.messagesKey : "messages";
	}

	@Override
	@SuppressWarnings("unchecked")
	public Map<String, Object> apply(OverAllState state, RunnableConfig config) throws Exception {
		// Build tool callbacks from descriptors
		ToolCallback[] toolCallbacks = descriptors.stream()
				.map(SubAgentDescriptor::toRoutingToolCallback)
				.toArray(ToolCallback[]::new);

		// Extract message history from state
		List<Message> messages = (List<Message>) state.value(messagesKey).orElse(List.of());

		// Call the routing LLM
		ChatResponse response = chatClient.prompt()
				.system(systemPrompt)
				.messages(messages)
				.tools(toolCallbacks)
				.call()
				.chatResponse();

		AssistantMessage assistantMessage = response.getResult().getOutput();
		List<AssistantMessage.ToolCall> toolCalls = assistantMessage.getToolCalls();

		if (CollectionUtils.isEmpty(toolCalls)) {
			logger.debug("RouterLlmNode: no tool call made — routing DONE");
			return Map.of(RoutingDecision.STATE_KEY, RoutingDecision.DONE);
		}

		// Use the first tool call as the routing decision
		AssistantMessage.ToolCall chosen = toolCalls.get(0);
		String selectedAgent = chosen.name();
		String reasoning = extractReasoning(chosen.arguments());

		logger.debug("RouterLlmNode: routing to '{}', reasoning: {}", selectedAgent, reasoning);
		return Map.of(RoutingDecision.STATE_KEY, new RoutingDecision(selectedAgent, reasoning));
	}

	private String extractReasoning(String arguments) {
		if (arguments == null || arguments.isBlank()) {
			return null;
		}
		try {
			Map<?, ?> args = objectMapper.readValue(arguments, Map.class);
			Object r = args.get("reasoning");
			return r != null ? r.toString() : null;
		}
		catch (Exception e) {
			logger.trace("Could not parse reasoning from tool arguments: {}", e.getMessage());
			return null;
		}
	}

	public static Builder builder() {
		return new Builder();
	}

	public static final class Builder {

		private ChatClient.Builder chatClientBuilder;

		private List<SubAgentDescriptor> descriptors;

		private String systemPrompt;

		private String messagesKey;

		private Builder() {
		}

		public Builder chatClientBuilder(ChatClient.Builder chatClientBuilder) {
			this.chatClientBuilder = chatClientBuilder;
			return this;
		}

		public Builder descriptors(List<SubAgentDescriptor> descriptors) {
			this.descriptors = descriptors;
			return this;
		}

		public Builder systemPrompt(String systemPrompt) {
			this.systemPrompt = systemPrompt;
			return this;
		}

		public Builder messagesKey(String messagesKey) {
			this.messagesKey = messagesKey;
			return this;
		}

		public RouterLlmNode build() {
			return new RouterLlmNode(this);
		}

	}

}

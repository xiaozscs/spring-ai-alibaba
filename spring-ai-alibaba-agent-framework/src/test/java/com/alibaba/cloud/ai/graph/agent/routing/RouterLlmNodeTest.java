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
import com.alibaba.cloud.ai.graph.state.strategy.AppendStrategy;
import com.alibaba.cloud.ai.graph.state.strategy.ReplaceStrategy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link RouterLlmNode}.
 *
 * @author spring-ai-alibaba
 * @since 1.1.0
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("RouterLlmNode Tests")
class RouterLlmNodeTest {

	@Mock
	private ChatClient.Builder mockChatClientBuilder;

	@Mock
	private ChatClient mockChatClient;

	private ChatClient.ChatClientRequestSpec mockSpec;
	private ChatClient.CallResponseSpec mockCallSpec;

	private List<SubAgentDescriptor> descriptors;

	@BeforeEach
	void setUp() {
		// Wire up the full ChatClient mock chain
		mockSpec = mock(ChatClient.ChatClientRequestSpec.class);
		mockCallSpec = mock(ChatClient.CallResponseSpec.class);

		when(mockChatClientBuilder.build()).thenReturn(mockChatClient);
		when(mockChatClient.prompt()).thenReturn(mockSpec);
		when(mockSpec.system(anyString())).thenReturn(mockSpec);
		when(mockSpec.messages(any(List.class))).thenReturn(mockSpec);
		when(mockSpec.tools(any(Object[].class))).thenReturn(mockSpec);
		when(mockSpec.call()).thenReturn(mockCallSpec);

		descriptors = List.of(
				SubAgentDescriptor.of("campaign", "Handles campaign management tasks"),
				SubAgentDescriptor.of("audience", "Handles audience targeting tasks")
		);
	}

	private OverAllState buildState(Map<String, Object> data) {
		Map<String, com.alibaba.cloud.ai.graph.KeyStrategy> strategies = new HashMap<>();
		strategies.put("messages", new AppendStrategy());
		strategies.put(RoutingDecision.STATE_KEY, new ReplaceStrategy());
		OverAllState state = new OverAllState();
		state.registerKeyAndStrategy(strategies);
		state.updateState(data);
		return state;
	}

	@Test
	@DisplayName("shouldReturnRoutingDecisionWhenToolCallMade")
	void shouldReturnRoutingDecisionWhenToolCallMade() throws Exception {
		// Build mock tool call response
		AssistantMessage.ToolCall toolCall = new AssistantMessage.ToolCall(
				"call-1", "function", "campaign",
				"{\"prompt\":\"test\",\"reasoning\":\"user asked about campaign\"}");
		AssistantMessage assistantMessage = AssistantMessage.builder()
				.content("")
				.toolCalls(List.of(toolCall))
				.build();
		Generation generation = new Generation(assistantMessage);
		ChatResponse chatResponse = new ChatResponse(List.of(generation));
		when(mockCallSpec.chatResponse()).thenReturn(chatResponse);

		RouterLlmNode node = RouterLlmNode.builder()
				.chatClientBuilder(mockChatClientBuilder)
				.descriptors(descriptors)
				.build();

		OverAllState state = buildState(Map.of());
		Map<String, Object> result = node.apply(state, RunnableConfig.builder().build());

		assertNotNull(result);
		assertInstanceOf(RoutingDecision.class, result.get(RoutingDecision.STATE_KEY));
		RoutingDecision decision = (RoutingDecision) result.get(RoutingDecision.STATE_KEY);
		assertEquals("campaign", decision.selected());
		assertEquals("user asked about campaign", decision.reasoning());
	}

	@Test
	@DisplayName("shouldReturnDoneWhenNoToolCall")
	void shouldReturnDoneWhenNoToolCall() throws Exception {
		// Build mock response with empty tool calls
		AssistantMessage assistantMessage = AssistantMessage.builder()
				.content("I'll handle this directly")
				.build();
		Generation generation = new Generation(assistantMessage);
		ChatResponse chatResponse = new ChatResponse(List.of(generation));
		when(mockCallSpec.chatResponse()).thenReturn(chatResponse);

		RouterLlmNode node = RouterLlmNode.builder()
				.chatClientBuilder(mockChatClientBuilder)
				.descriptors(descriptors)
				.build();

		OverAllState state = buildState(Map.of());
		Map<String, Object> result = node.apply(state, RunnableConfig.builder().build());

		assertNotNull(result);
		assertInstanceOf(RoutingDecision.class, result.get(RoutingDecision.STATE_KEY));
		RoutingDecision decision = (RoutingDecision) result.get(RoutingDecision.STATE_KEY);
		assertEquals(RoutingDecision.DONE, decision);
	}

	@Test
	@DisplayName("shouldRequireChatClientBuilder")
	void shouldRequireChatClientBuilder() {
		assertThrows(Exception.class, () -> RouterLlmNode.builder()
				.descriptors(descriptors)
				.build());
	}

	@Test
	@DisplayName("shouldRequireAtLeastOneDescriptor")
	void shouldRequireAtLeastOneDescriptor() {
		assertThrows(Exception.class, () -> RouterLlmNode.builder()
				.chatClientBuilder(mockChatClientBuilder)
				.descriptors(List.of())
				.build());
	}

}

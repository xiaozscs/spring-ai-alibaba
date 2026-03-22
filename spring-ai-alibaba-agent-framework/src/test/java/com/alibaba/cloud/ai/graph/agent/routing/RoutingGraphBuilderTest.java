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

import com.alibaba.cloud.ai.graph.CompileConfig;
import com.alibaba.cloud.ai.graph.CompiledGraph;
import com.alibaba.cloud.ai.graph.agent.a2a.A2aRemoteAgent;
import com.alibaba.cloud.ai.graph.internal.node.Node;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;

import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link RoutingGraphBuilder}.
 *
 * @author spring-ai-alibaba
 * @since 1.1.0
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RoutingGraphBuilder Tests")
class RoutingGraphBuilderTest {

	@Mock
	private ChatClient.Builder mockChatClientBuilder;

	@Mock
	private ChatClient mockChatClient;

	/**
	 * Creates a mock A2aRemoteAgent whose asNode() returns a real Node with the given id.
	 * The node's action simply returns an empty state update, which is sufficient for
	 * graph compilation and topology tests.
	 */
	private A2aRemoteAgent mockAgentWithName(String agentName, String outputKey) {
		A2aRemoteAgent mockAgent = mock(A2aRemoteAgent.class);
		// Node id must equal the agent name for StateGraph.addNode(id, node) to succeed
		Node realNode = new Node(agentName,
				config -> (state, cfg) -> CompletableFuture.completedFuture(java.util.Map.of()));
		when(mockAgent.asNode(anyBoolean(), anyBoolean())).thenReturn(realNode);
		when(mockAgent.name()).thenReturn(agentName);
		when(mockAgent.getOutputKey()).thenReturn(outputKey);
		return mockAgent;
	}

	@Test
	@DisplayName("shouldRequireAtLeastOneSubAgent")
	void shouldRequireAtLeastOneSubAgent() {
		assertThrows(IllegalArgumentException.class, () ->
				RoutingGraphBuilder.builder()
						.chatClientBuilder(mockChatClientBuilder)
						.build());
	}

	@Test
	@DisplayName("shouldRejectMismatchedDescriptorAndAgentName")
	void shouldRejectMismatchedDescriptorAndAgentName() {
		// descriptor says "campaign" but agent returns "audience" - only name() is called before the assertion throws
		A2aRemoteAgent mismatchedAgent = mock(A2aRemoteAgent.class);
		when(mismatchedAgent.name()).thenReturn("audience");

		assertThrows(IllegalArgumentException.class, () ->
				RoutingGraphBuilder.builder()
						.chatClientBuilder(mockChatClientBuilder)
						.subAgent(SubAgentDescriptor.of("campaign", "Campaign tasks"), mismatchedAgent));
	}

	@Test
	@DisplayName("shouldBuildWithSingleAgent")
	void shouldBuildWithSingleAgent() throws Exception {
		// Stub ChatClient builder chain for RouterLlmNode construction
		when(mockChatClientBuilder.build()).thenReturn(mockChatClient);

		A2aRemoteAgent campaignAgent = mockAgentWithName("campaign", "output");

		RoutingGraphBuilder graphBuilder = RoutingGraphBuilder.builder()
				.chatClientBuilder(mockChatClientBuilder)
				.subAgent(SubAgentDescriptor.of("campaign", "Campaign tasks"), campaignAgent)
				.build();

		CompiledGraph compiled = graphBuilder.compile();
		assertNotNull(compiled, "Compiled graph should not be null");
	}

	@Test
	@DisplayName("shouldBuildWithMultipleAgents")
	void shouldBuildWithMultipleAgents() throws Exception {
		when(mockChatClientBuilder.build()).thenReturn(mockChatClient);

		A2aRemoteAgent campaignAgent = mockAgentWithName("campaign", "campaign_output");
		A2aRemoteAgent audienceAgent = mockAgentWithName("audience", "audience_output");

		CompiledGraph compiled = RoutingGraphBuilder.builder()
				.chatClientBuilder(mockChatClientBuilder)
				.subAgent(SubAgentDescriptor.of("campaign", "Campaign tasks"), campaignAgent)
				.subAgent(SubAgentDescriptor.of("audience", "Audience tasks"), audienceAgent)
				.build()
				.compile();

		assertNotNull(compiled);
	}

	@Test
	@DisplayName("shouldApplyCustomCompileConfig")
	void shouldApplyCustomCompileConfig() throws Exception {
		when(mockChatClientBuilder.build()).thenReturn(mockChatClient);

		A2aRemoteAgent agent = mockAgentWithName("campaign", "output");
		CompileConfig customConfig = CompileConfig.builder().recursionLimit(50).build();

		RoutingGraphBuilder graphBuilder = RoutingGraphBuilder.builder()
				.chatClientBuilder(mockChatClientBuilder)
				.subAgent(SubAgentDescriptor.of("campaign", "Campaign tasks"), agent)
				.compileConfig(customConfig)
				.build();

		// Should compile successfully with custom config
		CompiledGraph compiled = graphBuilder.compile();
		assertNotNull(compiled);
	}

}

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
package com.alibaba.cloud.ai.examples.marketing;

import com.alibaba.cloud.ai.graph.CompiledGraph;
import com.alibaba.cloud.ai.graph.agent.a2a.A2aRemoteAgent;
import com.alibaba.cloud.ai.graph.agent.routing.RoutingGraphBuilder;
import com.alibaba.cloud.ai.graph.agent.routing.SubAgentDescriptor;
import com.alibaba.cloud.ai.graph.exception.GraphStateException;
import io.a2a.spec.AgentCapabilities;
import io.a2a.spec.AgentCard;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Spring configuration that wires four marketing sub-domain {@link A2aRemoteAgent}s
 * through {@link RoutingGraphBuilder} to produce a single {@link CompiledGraph}.
 *
 * <p>Each remote agent is represented by an {@link AgentCard} whose {@code url}
 * points to the corresponding A2A service endpoint. The router LLM node inspects
 * the incoming query and delegates to the most relevant sub-domain agent.
 *
 * @author spring-ai-alibaba
 * @since 1.1.0
 */
@Configuration
public class MarketingAgentConfig {

	private final MarketingAgentProperties properties;

	private final ChatClient.Builder chatClientBuilder;

	public MarketingAgentConfig(final MarketingAgentProperties properties,
			final ChatClient.Builder chatClientBuilder) {
		this.properties = properties;
		this.chatClientBuilder = chatClientBuilder;
	}

	// -------------------------------------------------------------------------
	// AgentCapabilities shared by all sub-domain agents
	// -------------------------------------------------------------------------

	private AgentCapabilities streamingCapabilities() {
		return new AgentCapabilities.Builder()
				.streaming(true)
				.pushNotifications(false)
				.stateTransitionHistory(false)
				.build();
	}

	// -------------------------------------------------------------------------
	// Sub-domain A2A agents
	// -------------------------------------------------------------------------

	@Bean
	public A2aRemoteAgent campaignAgent() {
		final AgentCard card = new AgentCard.Builder()
				.name("campaign")
				.description("Campaign planning, management, execution, and reporting agent.")
				.url(properties.getCampaign().getUrl())
				.version("1.0")
				.capabilities(streamingCapabilities())
				.build();
		return new A2aRemoteAgent.Builder()
				.name("campaign")
				.description("Campaign planning, management, execution, and reporting.")
				.outputKey("campaign_output")
				.agentCard(card)
				.build();
	}

	@Bean
	public A2aRemoteAgent audienceAgent() {
		final AgentCard card = new AgentCard.Builder()
				.name("audience")
				.description("Audience segmentation, targeting, personas, and analysis agent.")
				.url(properties.getAudience().getUrl())
				.version("1.0")
				.capabilities(streamingCapabilities())
				.build();
		return new A2aRemoteAgent.Builder()
				.name("audience")
				.description("Audience segmentation, targeting, personas, and analysis.")
				.outputKey("audience_output")
				.agentCard(card)
				.build();
	}

	@Bean
	public A2aRemoteAgent creativeAgent() {
		final AgentCard card = new AgentCard.Builder()
				.name("creative")
				.description("Creative assets, copywriting, design briefs, and brand guidelines agent.")
				.url(properties.getCreative().getUrl())
				.version("1.0")
				.capabilities(streamingCapabilities())
				.build();
		return new A2aRemoteAgent.Builder()
				.name("creative")
				.description("Creative assets, copywriting, design briefs, and brand guidelines.")
				.outputKey("creative_output")
				.agentCard(card)
				.build();
	}

	@Bean
	public A2aRemoteAgent inventoryAgent() {
		final AgentCard card = new AgentCard.Builder()
				.name("inventory")
				.description("Ad inventory, placement, budget allocation, and media buying agent.")
				.url(properties.getInventory().getUrl())
				.version("1.0")
				.capabilities(streamingCapabilities())
				.build();
		return new A2aRemoteAgent.Builder()
				.name("inventory")
				.description("Ad inventory, placement, budget allocation, and media buying.")
				.outputKey("inventory_output")
				.agentCard(card)
				.build();
	}

	// -------------------------------------------------------------------------
	// Routing graph
	// -------------------------------------------------------------------------

	@Bean
	public CompiledGraph marketingRoutingGraph(
			final A2aRemoteAgent campaignAgent,
			final A2aRemoteAgent audienceAgent,
			final A2aRemoteAgent creativeAgent,
			final A2aRemoteAgent inventoryAgent) throws GraphStateException {
		return RoutingGraphBuilder.builder()
				.chatClientBuilder(chatClientBuilder)
				.subAgent(SubAgentDescriptor.of("campaign",
						"Campaign planning, management, execution, and reporting."), campaignAgent)
				.subAgent(SubAgentDescriptor.of("audience",
						"Audience segmentation, targeting, personas, and analysis."), audienceAgent)
				.subAgent(SubAgentDescriptor.of("creative",
						"Creative assets, copywriting, design briefs, and brand guidelines."), creativeAgent)
				.subAgent(SubAgentDescriptor.of("inventory",
						"Ad inventory, placement, budget allocation, and media buying."), inventoryAgent)
				.systemPrompt(properties.getRouterSystemPrompt())
				.build()
				.compile();
	}

}

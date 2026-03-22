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
package com.alibaba.cloud.ai.examples.marketing.approach5;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.alibaba.cloud.ai.graph.agent.ReactAgent;
import com.alibaba.cloud.ai.graph.agent.a2a.A2aRemoteAgent;
import com.alibaba.cloud.ai.graph.agent.tools.task.AsyncA2aTaskToolFactory;
import com.alibaba.cloud.ai.graph.agent.tools.task.AsyncTaskRegistry;
import com.alibaba.cloud.ai.graph.agent.tools.task.TaskStreamController;
import io.a2a.spec.AgentCapabilities;
import io.a2a.spec.AgentCard;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/**
 * Spring configuration for the performance marketing multi-agent system.
 *
 * <p>
 * Wires up 4 remote A2A sub-domain agents (campaign, audience, creative, inventory) with
 * the async 2-call pattern (Approach 5) and a main {@link ReactAgent} orchestrator.
 */
@Configuration
@EnableConfigurationProperties(MarketingAgentProperties.class)
@Import(TaskStreamController.class)
public class MarketingAgentConfig {

	private static final String SYSTEM_PROMPT = """
			You are a Performance Marketing Orchestrator. You coordinate 4 specialist agents:
			- Campaign Agent: Optimizes campaign budget allocation and performance tracking
			- Audience Agent: Analyzes audience segmentation and targeting
			- Creative Agent: Evaluates and generates ad creative recommendations
			- Inventory Agent: Manages ad inventory and placement optimization

			When given a marketing task:
			1. Start all relevant domain tasks using start_{domain}_task tools
			2. Collect results using get_{domain}_result tools
			3. Synthesize a comprehensive marketing strategy

			Always start tasks before getting results.
			""";

	private static final Map<String, String> DOMAIN_DESCRIPTIONS;

	static {
		DOMAIN_DESCRIPTIONS = new LinkedHashMap<>();
		DOMAIN_DESCRIPTIONS.put("campaign", "campaign optimization");
		DOMAIN_DESCRIPTIONS.put("audience", "audience segmentation");
		DOMAIN_DESCRIPTIONS.put("creative", "ad creative");
		DOMAIN_DESCRIPTIONS.put("inventory", "inventory management");
	}

	@Bean
	public AsyncTaskRegistry asyncTaskRegistry() {
		return new AsyncTaskRegistry();
	}

	@Bean
	public A2aRemoteAgent campaignRemoteAgent(final MarketingAgentProperties properties) {
		return buildRemoteAgent("campaign", DOMAIN_DESCRIPTIONS.get("campaign"), properties);
	}

	@Bean
	public A2aRemoteAgent audienceRemoteAgent(final MarketingAgentProperties properties) {
		return buildRemoteAgent("audience", DOMAIN_DESCRIPTIONS.get("audience"), properties);
	}

	@Bean
	public A2aRemoteAgent creativeRemoteAgent(final MarketingAgentProperties properties) {
		return buildRemoteAgent("creative", DOMAIN_DESCRIPTIONS.get("creative"), properties);
	}

	@Bean
	public A2aRemoteAgent inventoryRemoteAgent(final MarketingAgentProperties properties) {
		return buildRemoteAgent("inventory", DOMAIN_DESCRIPTIONS.get("inventory"), properties);
	}

	@Bean
	public AsyncA2aTaskToolFactory asyncA2aTaskToolFactory(final AsyncTaskRegistry registry) {
		return new AsyncA2aTaskToolFactory(registry);
	}

	@Bean
	public List<ToolCallback> marketingTools(
			final AsyncA2aTaskToolFactory factory,
			final A2aRemoteAgent campaignRemoteAgent,
			final A2aRemoteAgent audienceRemoteAgent,
			final A2aRemoteAgent creativeRemoteAgent,
			final A2aRemoteAgent inventoryRemoteAgent) {

		final Map<String, A2aRemoteAgent> agents = new LinkedHashMap<>();
		agents.put("campaign", campaignRemoteAgent);
		agents.put("audience", audienceRemoteAgent);
		agents.put("creative", creativeRemoteAgent);
		agents.put("inventory", inventoryRemoteAgent);

		return factory.createPairs(agents, DOMAIN_DESCRIPTIONS);
	}

	@Bean
	public ReactAgent marketingAgent(final ChatModel chatModel, final List<ToolCallback> marketingTools) {
		return ReactAgent.builder()
			.name("marketing-orchestrator")
			.description("Performance Marketing Orchestrator coordinating campaign, audience, creative, and inventory agents")
			.systemPrompt(SYSTEM_PROMPT)
			.model(chatModel)
			.tools(marketingTools)
			.build();
	}

	// -----------------------------------------------------------------------
	// private helpers
	// -----------------------------------------------------------------------

	private static A2aRemoteAgent buildRemoteAgent(final String domain, final String description,
			final MarketingAgentProperties properties) {
		final String url = properties.getAgentUrls().getOrDefault(domain, "http://localhost:8080");
		final AgentCapabilities capabilities = new AgentCapabilities.Builder().streaming(true).build();
		final AgentCard agentCard = new AgentCard.Builder()
			.name(domain)
			.description(description)
			.url(url)
			.capabilities(capabilities)
			.defaultInputModes(List.of("text/plain"))
			.defaultOutputModes(List.of("text/plain"))
			.version("1.0")
			.build();
		return A2aRemoteAgent.builder().name(domain).description(description).agentCard(agentCard).build();
	}

}

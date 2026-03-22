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
package com.alibaba.cloud.ai.examples.marketing.approach3;

import com.alibaba.cloud.ai.graph.agent.ReactAgent;
import com.alibaba.cloud.ai.graph.agent.tool.A2aStreamingTool;
import com.alibaba.cloud.ai.graph.agent.tool.StreamingToolCallback;
import com.alibaba.cloud.ai.graph.agent.tool.ToolStreamingChunkEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.lang.NonNull;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.Map;

/**
 * Configuration for the Marketing Agent using Approach 3: StreamingToolCallback with
 * ApplicationEventPublisher.
 *
 * <p>
 * This approach wraps each {@link A2aStreamingTool} with an
 * {@link EventPublishingStreamingTool} that publishes {@link ToolStreamingChunkEvent}
 * via Spring's {@link ApplicationEventPublisher} for each streaming chunk. This allows
 * SSE controllers to listen for events and push real-time updates to clients.
 * </p>
 *
 * @author disaster
 * @since 1.0.0
 */
@Configuration
@EnableConfigurationProperties(MarketingAgentProperties.class)
public class MarketingAgentConfig {

	private static final Logger logger = LoggerFactory.getLogger(MarketingAgentConfig.class);

	@Bean
	public ReactAgent marketingAgent(ChatModel chatModel, MarketingAgentProperties properties,
			ApplicationEventPublisher eventPublisher) {

		Map<String, String> agentUrls = properties.getAgentUrls();

		// Create A2aStreamingTool instances for each domain agent
		A2aStreamingTool campaignTool = new A2aStreamingTool("campaign_agent",
				"Handles marketing campaign planning, strategy, scheduling, and budget allocation.",
				agentUrls.getOrDefault("campaign", "http://localhost:8081"));

		A2aStreamingTool audienceTool = new A2aStreamingTool("audience_agent",
				"Handles audience segmentation, targeting, demographics analysis, and user profiling.",
				agentUrls.getOrDefault("audience", "http://localhost:8082"));

		A2aStreamingTool creativeTool = new A2aStreamingTool("creative_agent",
				"Handles creative content generation, ad copy writing, image descriptions, and A/B testing suggestions.",
				agentUrls.getOrDefault("creative", "http://localhost:8083"));

		A2aStreamingTool inventoryTool = new A2aStreamingTool("inventory_agent",
				"Handles ad inventory management, placement optimization, and availability checking.",
				agentUrls.getOrDefault("inventory", "http://localhost:8084"));

		// Wrap each tool with event publishing capability
		List<ToolCallback> tools = List.of(
				new EventPublishingStreamingTool(campaignTool, eventPublisher),
				new EventPublishingStreamingTool(audienceTool, eventPublisher),
				new EventPublishingStreamingTool(creativeTool, eventPublisher),
				new EventPublishingStreamingTool(inventoryTool, eventPublisher));

		return ReactAgent.builder()
			.name("marketing_orchestrator")
			.description("Orchestrates marketing tasks by delegating to specialized domain agents")
			.model(chatModel)
			.tools(tools)
			.enableLogging(true)
			.instruction(
					"You are a marketing orchestrator agent. Analyze the user's request and delegate "
							+ "to the appropriate domain agents: campaign_agent for campaign planning, "
							+ "audience_agent for audience targeting, creative_agent for content creation, "
							+ "and inventory_agent for ad inventory management. "
							+ "Synthesize the results from domain agents into a coherent response.")
			.build();
	}

	/**
	 * A decorator that wraps any {@link StreamingToolCallback} and publishes
	 * {@link ToolStreamingChunkEvent} for each streaming chunk via
	 * {@link ApplicationEventPublisher}.
	 *
	 * <p>
	 * This allows SSE controllers or other event listeners to receive real-time
	 * streaming updates from tool executions without requiring the framework's
	 * internal {@code AgentToolNode} to have an event publisher configured.
	 * </p>
	 */
	static class EventPublishingStreamingTool implements StreamingToolCallback {

		private final StreamingToolCallback delegate;

		private final ApplicationEventPublisher eventPublisher;

		EventPublishingStreamingTool(StreamingToolCallback delegate, ApplicationEventPublisher eventPublisher) {
			this.delegate = delegate;
			this.eventPublisher = eventPublisher;
		}

		@Override
		public ToolDefinition getToolDefinition() {
			return delegate.getToolDefinition();
		}

		@Override
		public ToolMetadata getToolMetadata() {
			return delegate.getToolMetadata();
		}

		@Override
		public String call(String toolInput) {
			return delegate.call(toolInput);
		}

		@Override
		public String call(String toolInput, ToolContext toolContext) {
			return delegate.call(toolInput, toolContext);
		}

		@NonNull
		@Override
		public Flux<String> callStreaming(String arguments, ToolContext context) {
			String toolName = delegate.getToolDefinition().name();
			return delegate.callStreaming(arguments, context).doOnNext(chunk -> {
				try {
					eventPublisher
						.publishEvent(new ToolStreamingChunkEvent(this, toolName + "_" + System.nanoTime(),
								chunk, toolName));
				}
				catch (Exception e) {
					logger.warn("Failed to publish ToolStreamingChunkEvent for tool {}: {}", toolName,
							e.getMessage());
				}
			});
		}

	}

}

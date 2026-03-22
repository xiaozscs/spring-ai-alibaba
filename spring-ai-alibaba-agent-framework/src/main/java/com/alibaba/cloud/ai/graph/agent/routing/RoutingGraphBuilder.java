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
import com.alibaba.cloud.ai.graph.KeyStrategy;
import com.alibaba.cloud.ai.graph.StateGraph;
import com.alibaba.cloud.ai.graph.action.AsyncEdgeAction;
import com.alibaba.cloud.ai.graph.action.AsyncNodeActionWithConfig;
import com.alibaba.cloud.ai.graph.agent.a2a.A2aRemoteAgent;
import com.alibaba.cloud.ai.graph.exception.GraphStateException;
import com.alibaba.cloud.ai.graph.state.strategy.AppendStrategy;
import com.alibaba.cloud.ai.graph.state.strategy.ReplaceStrategy;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.util.Assert;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static com.alibaba.cloud.ai.graph.StateGraph.END;
import static com.alibaba.cloud.ai.graph.StateGraph.START;

/**
 * Fluent builder for a streaming multi-agent routing graph.
 *
 * <p>An LLM ({@link RouterLlmNode}) dynamically selects which sub-domain
 * {@link A2aRemoteAgent} to invoke. Because each sub-agent runs as a graph node,
 * its SSE streaming output flows through {@code NodeExecutor.getEmbedFlux} with
 * zero additional streaming infrastructure.
 *
 * <p>The {@link SubAgentDescriptor#name()} <strong>must match</strong> the
 * corresponding {@link A2aRemoteAgent}'s {@code name()} property, since the
 * graph node id is derived from {@code agent.name()} via {@code agent.asNode()}.
 *
 * <p>Usage:
 * <pre>{@code
 * CompiledGraph graph = RoutingGraphBuilder.builder()
 *     .chatClientBuilder(chatClientBuilder)
 *     .subAgent(SubAgentDescriptor.of("campaign", "Campaign tasks"), campaignAgent)
 *     .subAgent(SubAgentDescriptor.of("audience", "Audience tasks"), audienceAgent)
 *     .systemPrompt("Route to the correct marketing sub-domain agent.")
 *     .build()
 *     .compile();
 * }</pre>
 *
 * @author spring-ai-alibaba
 * @since 1.1.0
 */
public class RoutingGraphBuilder {

	private static final String ROUTER_NODE = "router";

	private final RouterLlmNode routerNode;

	private final LinkedHashMap<String, A2aRemoteAgent> subAgents;

	private final CompileConfig compileConfig;

	private RoutingGraphBuilder(Builder builder) {
		this.routerNode = builder.routerNodeBuilder.build();
		this.subAgents = new LinkedHashMap<>(builder.subAgents);
		this.compileConfig = builder.compileConfig != null ? builder.compileConfig : CompileConfig.builder().build();
	}

	/**
	 * Compiles the routing graph.
	 * Topology: START → router → conditional edges → sub-agent nodes → END
	 *
	 * <p>Each sub-agent node id is the agent's {@code name()} value (set via
	 * {@link A2aRemoteAgent.Builder#name(String)}), which must equal the
	 * corresponding {@link SubAgentDescriptor#name()} for routing to work correctly.
	 *
	 * @return compiled graph ready for streaming execution
	 * @throws GraphStateException if graph topology is invalid
	 */
	public CompiledGraph compile() throws GraphStateException {
		// Build key strategy map
		Map<String, KeyStrategy> strategies = new HashMap<>();
		strategies.put("messages", new AppendStrategy());
		strategies.put(RoutingDecision.STATE_KEY, new ReplaceStrategy());
		for (A2aRemoteAgent agent : subAgents.values()) {
			strategies.put(agent.getOutputKey(), new ReplaceStrategy());
		}

		StateGraph stateGraph = new StateGraph(ROUTER_NODE, () -> strategies);

		// Router node
		stateGraph.addNode(ROUTER_NODE, AsyncNodeActionWithConfig.node_async(routerNode));
		stateGraph.addEdge(START, ROUTER_NODE);

		// Sub-agent nodes — node id must equal agent.name() due to StateGraph constraint
		for (A2aRemoteAgent agent : subAgents.values()) {
			stateGraph.addNode(agent.name(), agent.asNode(true, false));
			stateGraph.addEdge(agent.name(), END);
		}

		// Conditional edges from router: routing_decision.selected() → node name or END
		Map<String, String> destinations = new LinkedHashMap<>();
		for (String key : subAgents.keySet()) {
			destinations.put(key, key);
		}
		destinations.put(RoutingDecision.DONE.selected(), END);

		AsyncEdgeAction routingEdge = state -> {
			RoutingDecision decision = (RoutingDecision) state.value(RoutingDecision.STATE_KEY)
					.orElse(RoutingDecision.DONE);
			return CompletableFuture.completedFuture(decision.selected());
		};

		stateGraph.addConditionalEdges(ROUTER_NODE, routingEdge, destinations);

		return stateGraph.compile(compileConfig);
	}

	public static Builder builder() {
		return new Builder();
	}

	public static final class Builder {

		private final RouterLlmNode.Builder routerNodeBuilder = RouterLlmNode.builder();

		private final LinkedHashMap<String, A2aRemoteAgent> subAgents = new LinkedHashMap<>();

		private final List<SubAgentDescriptor> descriptors = new ArrayList<>();

		private CompileConfig compileConfig;

		private Builder() {
		}

		public Builder chatClientBuilder(ChatClient.Builder chatClientBuilder) {
			routerNodeBuilder.chatClientBuilder(chatClientBuilder);
			return this;
		}

		/**
		 * Register a sub-domain agent with its routing descriptor.
		 * The {@link SubAgentDescriptor#name()} is used as the routing key and
		 * <strong>must match</strong> the agent's {@code name()} property.
		 */
		public Builder subAgent(SubAgentDescriptor descriptor, A2aRemoteAgent agent) {
			Assert.isTrue(descriptor.name().equals(agent.name()),
					"SubAgentDescriptor name '" + descriptor.name()
							+ "' must match A2aRemoteAgent name '" + agent.name() + "'");
			descriptors.add(descriptor);
			subAgents.put(descriptor.name(), agent);
			routerNodeBuilder.descriptors(List.copyOf(descriptors));
			return this;
		}

		public Builder systemPrompt(String systemPrompt) {
			routerNodeBuilder.systemPrompt(systemPrompt);
			return this;
		}

		public Builder compileConfig(CompileConfig compileConfig) {
			this.compileConfig = compileConfig;
			return this;
		}

		public RoutingGraphBuilder build() {
			Assert.notEmpty(subAgents, "at least one subAgent must be registered");
			return new RoutingGraphBuilder(this);
		}

	}

}

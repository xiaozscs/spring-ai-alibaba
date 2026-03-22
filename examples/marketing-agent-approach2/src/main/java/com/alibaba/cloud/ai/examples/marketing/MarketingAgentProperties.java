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

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for the marketing agent demo.
 *
 * <p>Each sub-domain agent is backed by a remote A2A service. Set their base URLs
 * via {@code marketing.agent.campaign.url}, etc. in {@code application.yml}.
 *
 * @author spring-ai-alibaba
 * @since 1.1.0
 */
@ConfigurationProperties(prefix = "marketing.agent")
public class MarketingAgentProperties {

	/**
	 * System prompt injected into the router LLM node.
	 * Guides the LLM on how to route marketing queries to the right sub-domain.
	 */
	private String routerSystemPrompt = """
			You are a marketing operations router. Based on the user's request, \
			select the most appropriate marketing sub-domain agent:
			- campaign: campaign planning, management, execution, and reporting
			- audience: audience segmentation, targeting, personas, and analysis
			- creative: creative assets, copywriting, design briefs, and brand guidelines
			- inventory: ad inventory, placement, budget allocation, and media buying
			Route ONLY to one agent. If the task is complete, do not route further.""";

	private AgentEndpoint campaign = new AgentEndpoint("http://localhost:8081");

	private AgentEndpoint audience = new AgentEndpoint("http://localhost:8082");

	private AgentEndpoint creative = new AgentEndpoint("http://localhost:8083");

	private AgentEndpoint inventory = new AgentEndpoint("http://localhost:8084");

	public String getRouterSystemPrompt() {
		return routerSystemPrompt;
	}

	public void setRouterSystemPrompt(final String routerSystemPrompt) {
		this.routerSystemPrompt = routerSystemPrompt;
	}

	public AgentEndpoint getCampaign() {
		return campaign;
	}

	public void setCampaign(final AgentEndpoint campaign) {
		this.campaign = campaign;
	}

	public AgentEndpoint getAudience() {
		return audience;
	}

	public void setAudience(final AgentEndpoint audience) {
		this.audience = audience;
	}

	public AgentEndpoint getCreative() {
		return creative;
	}

	public void setCreative(final AgentEndpoint creative) {
		this.creative = creative;
	}

	public AgentEndpoint getInventory() {
		return inventory;
	}

	public void setInventory(final AgentEndpoint inventory) {
		this.inventory = inventory;
	}

	/**
	 * Connection details for a single sub-domain agent's remote A2A endpoint.
	 */
	public static class AgentEndpoint {

		/** Base URL of the remote A2A agent (used to POST JSON-RPC messages). */
		private String url;

		public AgentEndpoint() {
			this.url = "http://localhost:8080";
		}

		public AgentEndpoint(final String url) {
			this.url = url;
		}

		public String getUrl() {
			return url;
		}

		public void setUrl(final String url) {
			this.url = url;
		}

	}

}

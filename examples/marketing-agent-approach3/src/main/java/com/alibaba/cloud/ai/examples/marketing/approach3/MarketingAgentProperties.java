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

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.HashMap;
import java.util.Map;

/**
 * Configuration properties for mapping domain agent names to their A2A base URLs.
 *
 * <p>
 * Example configuration in {@code application.yml}:
 * </p>
 * <pre>
 * marketing:
 *   agent:
 *     agent-urls:
 *       campaign: http://localhost:8081
 *       audience: http://localhost:8082
 *       creative: http://localhost:8083
 *       inventory: http://localhost:8084
 * </pre>
 *
 * @author disaster
 * @since 1.0.0
 */
@ConfigurationProperties(prefix = "marketing.agent")
public class MarketingAgentProperties {

	/**
	 * Map of domain name to A2A agent base URL.
	 */
	private Map<String, String> agentUrls = new HashMap<>();

	public Map<String, String> getAgentUrls() {
		return agentUrls;
	}

	public void setAgentUrls(Map<String, String> agentUrls) {
		this.agentUrls = agentUrls;
	}

}

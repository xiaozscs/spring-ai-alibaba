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

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * Spring Boot application entry point for the Marketing Agent demo.
 *
 * <p>Demonstrates Approach 2 (Graph Node Embedding): four marketing sub-domain
 * A2A agents (campaign, audience, creative, inventory) are wired through
 * {@link com.alibaba.cloud.ai.graph.agent.routing.RoutingGraphBuilder}.
 * An embedded LLM router selects the appropriate sub-agent for each query.
 *
 * @author spring-ai-alibaba
 * @since 1.1.0
 */
@SpringBootApplication
@EnableConfigurationProperties(MarketingAgentProperties.class)
public class MarketingAgentApplication {

	public static void main(String[] args) {
		SpringApplication.run(MarketingAgentApplication.class, args);
	}

}

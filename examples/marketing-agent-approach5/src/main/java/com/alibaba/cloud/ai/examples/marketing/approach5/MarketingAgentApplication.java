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

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Marketing Agent Approach 5 - Async 2-call pattern for a performance marketing
 * multi-agent system. Demonstrates wiring 4 remote A2A sub-domain agents (campaign,
 * audience, creative, inventory) with a main ReactAgent using async task tools.
 */
@SpringBootApplication
public class MarketingAgentApplication {

	public static void main(final String[] args) {
		SpringApplication.run(MarketingAgentApplication.class, args);
	}

}

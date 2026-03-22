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
import com.alibaba.cloud.ai.graph.exception.GraphRunnerException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * REST controller for the marketing agent (blocking endpoint).
 *
 * <p>
 * Exposes a {@code POST /marketing} endpoint that invokes the marketing orchestrator
 * agent and returns the final result. For real-time streaming of tool execution
 * progress, use the SSE endpoint in {@link MarketingStreamController}.
 * </p>
 *
 * @author disaster
 * @since 1.0.0
 */
@RestController
@RequestMapping("/marketing")
public class MarketingAgentController {

	private static final Logger logger = LoggerFactory.getLogger(MarketingAgentController.class);

	private final ReactAgent marketingAgent;

	public MarketingAgentController(ReactAgent marketingAgent) {
		this.marketingAgent = marketingAgent;
	}

	@PostMapping
	public ResponseEntity<Map<String, String>> execute(@RequestBody MarketingRequest request) {
		logger.info("Received marketing request: {}", request.prompt());

		try {
			AssistantMessage result = marketingAgent.call(request.prompt());
			String responseText = result.getText();

			logger.info("Marketing agent completed. Response length: {}", responseText.length());
			return ResponseEntity.ok(Map.of("result", responseText));
		}
		catch (GraphRunnerException e) {
			logger.error("Marketing agent execution failed: {}", e.getMessage(), e);
			return ResponseEntity.internalServerError()
				.body(Map.of("error", e.getMessage() != null ? e.getMessage() : "Agent execution failed"));
		}
	}

	/**
	 * Request body for the marketing agent endpoint.
	 */
	public record MarketingRequest(String prompt) {
	}

}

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

import java.util.Map;

import com.alibaba.cloud.ai.graph.agent.ReactAgent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller exposing the marketing agent endpoint.
 *
 * <p>
 * {@code POST /marketing} accepts a JSON body {@code {"prompt": "..."}} and returns the
 * agent's synthesized marketing strategy as plain text.
 */
@RestController
public class MarketingAgentController {

	private static final Logger log = LoggerFactory.getLogger(MarketingAgentController.class);

	private final ReactAgent marketingAgent;

	public MarketingAgentController(final ReactAgent marketingAgent) {
		this.marketingAgent = marketingAgent;
	}

	/**
	 * Invokes the marketing orchestrator agent with the given prompt and returns the
	 * result.
	 * @param body JSON object with a {@code prompt} field
	 * @return the agent's response text
	 */
	@PostMapping("/marketing")
	public ResponseEntity<String> runMarketingAgent(@RequestBody final Map<String, String> body) {
		final String prompt = body.get("prompt");
		if (prompt == null || prompt.isBlank()) {
			return ResponseEntity.badRequest().body("Missing 'prompt' field in request body");
		}
		log.info("Received marketing request: {}", prompt);
		try {
			final AssistantMessage response = marketingAgent.call(prompt);
			return ResponseEntity.ok(response.getText());
		}
		catch (final Exception ex) {
			log.error("Error running marketing agent", ex);
			return ResponseEntity.internalServerError().body("Error: " + ex.getMessage());
		}
	}

}

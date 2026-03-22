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

import com.alibaba.cloud.ai.graph.agent.ReactAgent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * WebFlux REST controller exposing the marketing agent endpoint.
 *
 * <p>
 * {@code POST /marketing} accepts a JSON body {@code {"prompt": "..."}} and returns the
 * agent's synthesized marketing strategy as a JSON string.
 *
 * <p>
 * The application uses a pure WebFlux stack (no spring-boot-starter-web) so that the
 * {@link com.alibaba.cloud.ai.graph.agent.tools.task.TaskStreamController} SSE
 * {@code RouterFunction} works without a mixed-stack conflict.
 */
@RestController
public class MarketingAgentController {

	private static final Logger log = LoggerFactory.getLogger(MarketingAgentController.class);

	/**
	 * Immutable request body record.
	 */
	public record MarketingRequest(String prompt) {
	}

	private final ReactAgent marketingAgent;

	public MarketingAgentController(final ReactAgent marketingAgent) {
		this.marketingAgent = marketingAgent;
	}

	/**
	 * Invokes the marketing orchestrator agent with the given prompt and returns the
	 * result.
	 *
	 * @param request JSON body containing the {@code prompt} field
	 * @return {@link Mono} emitting the agent's response text
	 */
	@PostMapping(value = "/marketing", produces = MediaType.APPLICATION_JSON_VALUE)
	public Mono<String> handleMarketingRequest(@RequestBody final MarketingRequest request) {
		if (request.prompt() == null || request.prompt().isBlank()) {
			return Mono.error(new IllegalArgumentException("Missing or blank 'prompt' field in request body"));
		}
		log.info("Received marketing request: {}", request.prompt());

		// marketingAgent.call() is a blocking graph execution; offload it to
		// boundedElastic() so it does not block the WebFlux event-loop threads.
		return Mono.fromCallable(() -> {
			final AssistantMessage response = marketingAgent.call(request.prompt());
			return response != null ? response.getText() : "No response";
		}).subscribeOn(Schedulers.boundedElastic());
	}

}

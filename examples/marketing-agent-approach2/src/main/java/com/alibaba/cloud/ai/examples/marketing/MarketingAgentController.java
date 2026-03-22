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

import com.alibaba.cloud.ai.graph.CompiledGraph;
import com.alibaba.cloud.ai.graph.NodeOutput;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.util.Map;

/**
 * REST controller that exposes the marketing routing graph over HTTP.
 *
 * <p>POST /api/marketing/chat — streams node outputs as newline-delimited
 * text events (Server-Sent Events). Each line is the string representation
 * of one {@link NodeOutput} produced by the graph.
 *
 * @author spring-ai-alibaba
 * @since 1.1.0
 */
@RestController
@RequestMapping("/api/marketing")
public class MarketingAgentController {

	private static final Logger log = LoggerFactory.getLogger(MarketingAgentController.class);

	private final CompiledGraph marketingRoutingGraph;

	public MarketingAgentController(final CompiledGraph marketingRoutingGraph) {
		this.marketingRoutingGraph = marketingRoutingGraph;
	}

	/**
	 * Stream a marketing query through the routing graph.
	 *
	 * <p>Request body is a JSON object with a single {@code message} field, e.g.:
	 * <pre>{"message": "Create a campaign targeting 25-34 year-old urban professionals."}</pre>
	 *
	 * @param request JSON body containing the {@code message} key
	 * @return SSE stream of node output text
	 */
	@PostMapping(path = "/chat", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public Flux<String> chat(@RequestBody final Map<String, String> request) {
		final String message = request.getOrDefault("message", "");
		log.info("Marketing routing graph request: {}", message);

		return Flux.from(marketingRoutingGraph.stream(
						Map.of("messages", message), null))
				.map(NodeOutput::toString)
				.doOnError(e -> log.error("Marketing graph error", e));
	}

	/**
	 * Health-check endpoint.
	 *
	 * @return simple OK string
	 */
	@GetMapping("/health")
	public String health() {
		return "OK";
	}

}

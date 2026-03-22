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

import org.springframework.util.Assert;

/**
 * Represents the routing decision made by the {@link RouterLlmNode}.
 * The {@code selected} field identifies which sub-domain agent to invoke next.
 * Use {@link #DONE} when no further routing is needed.
 *
 * @author spring-ai-alibaba
 * @since 1.1.0
 */
public record RoutingDecision(String selected, String reasoning) {

	/** Sentinel value indicating that routing is complete. */
	public static final RoutingDecision DONE = new RoutingDecision("__done__", null);

	/** State key under which this is stored in {@code OverAllState}. */
	public static final String STATE_KEY = "routing_decision";

	public RoutingDecision {
		Assert.hasText(selected, "selected agent name must not be blank");
	}

	/** Returns true if this is the terminal "done" routing decision. */
	public boolean isDone() {
		return DONE.selected().equals(this.selected());
	}
}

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

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for {@link RoutingDecision}.
 *
 * @author spring-ai-alibaba
 * @since 1.1.0
 */
@DisplayName("RoutingDecision Tests")
class RoutingDecisionTest {

	@Test
	@DisplayName("shouldCreateWithSelectedAndReasoning")
	void shouldCreateWithSelectedAndReasoning() {
		RoutingDecision decision = new RoutingDecision("campaign", "User asked about campaign");

		assertEquals("campaign", decision.selected());
		assertEquals("User asked about campaign", decision.reasoning());
	}

	@Test
	@DisplayName("shouldCreateWithNullReasoning")
	void shouldCreateWithNullReasoning() {
		RoutingDecision decision = new RoutingDecision("audience", null);

		assertEquals("audience", decision.selected());
		assertNull(decision.reasoning());
	}

	@Test
	@DisplayName("shouldRejectNullSelected")
	void shouldRejectNullSelected() {
		IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
				() -> new RoutingDecision(null, "some reasoning"));

		assertNotNull(ex.getMessage());
	}

	@Test
	@DisplayName("shouldRejectBlankSelected")
	void shouldRejectBlankSelected() {
		IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
				() -> new RoutingDecision("   ", "some reasoning"));

		assertNotNull(ex.getMessage());
	}

	@Test
	@DisplayName("doneSentinelValue")
	void doneSentinelValue() {
		assertEquals("__done__", RoutingDecision.DONE.selected());
		assertTrue(RoutingDecision.DONE.isDone());
	}

	@Test
	@DisplayName("nonDoneIsNotDone")
	void nonDoneIsNotDone() {
		RoutingDecision decision = new RoutingDecision("campaign", null);

		assertFalse(decision.isDone());
	}

}

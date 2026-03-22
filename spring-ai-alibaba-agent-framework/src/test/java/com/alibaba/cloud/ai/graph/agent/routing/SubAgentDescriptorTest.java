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
import org.springframework.ai.tool.ToolCallback;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for {@link SubAgentDescriptor}.
 *
 * @author spring-ai-alibaba
 * @since 1.1.0
 */
@DisplayName("SubAgentDescriptor Tests")
class SubAgentDescriptorTest {

	@Test
	@DisplayName("shouldExposeNameAndDescription")
	void shouldExposeNameAndDescription() {
		SubAgentDescriptor descriptor = new SubAgentDescriptor("campaign", "Handles campaign tasks");

		assertEquals("campaign", descriptor.name());
		assertEquals("Handles campaign tasks", descriptor.description());
	}

	@Test
	@DisplayName("shouldBuildToolCallbackWithCorrectName")
	void shouldBuildToolCallbackWithCorrectName() {
		SubAgentDescriptor descriptor = SubAgentDescriptor.of("audience", "Audience targeting agent");

		ToolCallback callback = descriptor.toRoutingToolCallback();

		assertNotNull(callback);
		assertEquals("audience", callback.getToolDefinition().name());
	}

	@Test
	@DisplayName("shouldBuildToolCallbackWithDescription")
	void shouldBuildToolCallbackWithDescription() {
		SubAgentDescriptor descriptor = SubAgentDescriptor.of("analytics", "Analytics and reporting agent");

		ToolCallback callback = descriptor.toRoutingToolCallback();

		assertNotNull(callback);
		assertTrue(callback.getToolDefinition().description().contains("Analytics and reporting agent"),
				"Tool description should contain the descriptor description");
	}

	@Test
	@DisplayName("ofFactoryMethod")
	void ofFactoryMethod() {
		SubAgentDescriptor descriptor = SubAgentDescriptor.of("campaign", "Campaign management");

		assertEquals("campaign", descriptor.name());
		assertEquals("Campaign management", descriptor.description());
	}

	@Test
	@DisplayName("shouldRejectNullName")
	void shouldRejectNullName() {
		assertThrows(IllegalArgumentException.class,
				() -> new SubAgentDescriptor(null, "Some description"));
	}

	@Test
	@DisplayName("shouldRejectBlankDescription")
	void shouldRejectBlankDescription() {
		assertThrows(IllegalArgumentException.class,
				() -> new SubAgentDescriptor("campaign", "   "));
	}

}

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
package com.alibaba.cloud.ai.graph.agent.tool;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEvent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for {@link ToolStreamingChunkEvent}.
 *
 * @author disaster
 * @since 1.0.0
 */
@DisplayName("ToolStreamingChunkEvent Tests")
class ToolStreamingChunkEventTest {

	private static final Object SOURCE = new Object();

	private static final String TOOL_CALL_ID = "call-123";

	private static final String CHUNK_TEXT = "Searching...";

	private static final String AGENT_NAME = "web-search-agent";

	@Test
	@DisplayName("constructor should set all fields correctly")
	void constructor_shouldSetAllFields() {
		ToolStreamingChunkEvent event = new ToolStreamingChunkEvent(SOURCE, TOOL_CALL_ID, CHUNK_TEXT, AGENT_NAME);

		assertEquals(TOOL_CALL_ID, event.getToolCallId());
		assertEquals(CHUNK_TEXT, event.getChunkText());
		assertEquals(AGENT_NAME, event.getAgentName());
	}

	@Test
	@DisplayName("getToolCallId should return the tool call ID")
	void getToolCallId_shouldReturnCorrectValue() {
		ToolStreamingChunkEvent event = new ToolStreamingChunkEvent(SOURCE, "tc-456", CHUNK_TEXT, AGENT_NAME);

		assertEquals("tc-456", event.getToolCallId());
	}

	@Test
	@DisplayName("getChunkText should return the chunk text")
	void getChunkText_shouldReturnCorrectValue() {
		ToolStreamingChunkEvent event = new ToolStreamingChunkEvent(SOURCE, TOOL_CALL_ID, "Result found", AGENT_NAME);

		assertEquals("Result found", event.getChunkText());
	}

	@Test
	@DisplayName("getAgentName should return the agent name")
	void getAgentName_shouldReturnCorrectValue() {
		ToolStreamingChunkEvent event = new ToolStreamingChunkEvent(SOURCE, TOOL_CALL_ID, CHUNK_TEXT, "my-agent");

		assertEquals("my-agent", event.getAgentName());
	}

	@Test
	@DisplayName("getSource should return the source object from ApplicationEvent")
	void getSource_shouldReturnSourceObject() {
		Object source = "test-source";
		ToolStreamingChunkEvent event = new ToolStreamingChunkEvent(source, TOOL_CALL_ID, CHUNK_TEXT, AGENT_NAME);

		assertSame(source, event.getSource());
	}

	@Test
	@DisplayName("null toolCallId should throw NullPointerException")
	void nullToolCallId_shouldThrowNullPointerException() {
		NullPointerException exception = assertThrows(NullPointerException.class,
				() -> new ToolStreamingChunkEvent(SOURCE, null, CHUNK_TEXT, AGENT_NAME));

		assertTrue(exception.getMessage().contains("toolCallId"));
	}

	@Test
	@DisplayName("null chunkText should throw NullPointerException")
	void nullChunkText_shouldThrowNullPointerException() {
		NullPointerException exception = assertThrows(NullPointerException.class,
				() -> new ToolStreamingChunkEvent(SOURCE, TOOL_CALL_ID, null, AGENT_NAME));

		assertTrue(exception.getMessage().contains("chunkText"));
	}

	@Test
	@DisplayName("null agentName should be allowed")
	void nullAgentName_shouldBeAllowed() {
		ToolStreamingChunkEvent event = new ToolStreamingChunkEvent(SOURCE, TOOL_CALL_ID, CHUNK_TEXT, null);

		assertNull(event.getAgentName());
		assertEquals(TOOL_CALL_ID, event.getToolCallId());
		assertEquals(CHUNK_TEXT, event.getChunkText());
	}

	@Test
	@DisplayName("toString should include relevant field values")
	void toString_shouldIncludeFieldValues() {
		ToolStreamingChunkEvent event = new ToolStreamingChunkEvent(SOURCE, TOOL_CALL_ID, CHUNK_TEXT, AGENT_NAME);
		String str = event.toString();

		assertTrue(str.contains("ToolStreamingChunkEvent"), "Should contain class name");
		assertTrue(str.contains(TOOL_CALL_ID), "Should contain toolCallId");
		assertTrue(str.contains(CHUNK_TEXT), "Should contain chunkText");
		assertTrue(str.contains(AGENT_NAME), "Should contain agentName");
	}

	@Test
	@DisplayName("should be an instance of ApplicationEvent")
	void shouldBeApplicationEvent() {
		ToolStreamingChunkEvent event = new ToolStreamingChunkEvent(SOURCE, TOOL_CALL_ID, CHUNK_TEXT, AGENT_NAME);

		assertInstanceOf(ApplicationEvent.class, event);
	}

	@Test
	@DisplayName("getTimestamp should return a positive value from ApplicationEvent")
	void getTimestamp_shouldReturnPositiveValue() {
		long before = System.currentTimeMillis();
		ToolStreamingChunkEvent event = new ToolStreamingChunkEvent(SOURCE, TOOL_CALL_ID, CHUNK_TEXT, AGENT_NAME);
		long after = System.currentTimeMillis();

		assertTrue(event.getTimestamp() >= before, "Timestamp should be >= creation start time");
		assertTrue(event.getTimestamp() <= after, "Timestamp should be <= creation end time");
	}

}

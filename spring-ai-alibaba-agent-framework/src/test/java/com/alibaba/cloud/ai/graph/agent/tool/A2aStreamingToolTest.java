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

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.TypeReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for {@link A2aStreamingTool}.
 *
 * <p>
 * Tests cover constructor validation, tool definition/metadata, SSE parsing logic, and
 * request building. No integration tests requiring a running server are included.
 * </p>
 *
 * @author disaster
 * @since 1.0.0
 */
@DisplayName("A2aStreamingTool Tests")
class A2aStreamingToolTest {

	private static final String TEST_NAME = "remoteAgent";

	private static final String TEST_DESCRIPTION = "A remote A2A agent for research";

	private static final String TEST_URL = "http://localhost:8080/a2a";

	@Nested
	@DisplayName("Constructor Validation Tests")
	class ConstructorValidationTests {

		@Test
		@DisplayName("should throw IllegalArgumentException when name is null")
		void shouldThrow_whenNameIsNull() {
			IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
					() -> new A2aStreamingTool(null, TEST_DESCRIPTION, TEST_URL));
			assertEquals("name must not be null or blank", ex.getMessage());
		}

		@Test
		@DisplayName("should throw IllegalArgumentException when name is blank")
		void shouldThrow_whenNameIsBlank() {
			IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
					() -> new A2aStreamingTool("  ", TEST_DESCRIPTION, TEST_URL));
			assertEquals("name must not be null or blank", ex.getMessage());
		}

		@Test
		@DisplayName("should throw IllegalArgumentException when description is null")
		void shouldThrow_whenDescriptionIsNull() {
			IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
					() -> new A2aStreamingTool(TEST_NAME, null, TEST_URL));
			assertEquals("description must not be null or blank", ex.getMessage());
		}

		@Test
		@DisplayName("should throw IllegalArgumentException when description is blank")
		void shouldThrow_whenDescriptionIsBlank() {
			IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
					() -> new A2aStreamingTool(TEST_NAME, "", TEST_URL));
			assertEquals("description must not be null or blank", ex.getMessage());
		}

		@Test
		@DisplayName("should throw IllegalArgumentException when agentUrl is null")
		void shouldThrow_whenAgentUrlIsNull() {
			IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
					() -> new A2aStreamingTool(TEST_NAME, TEST_DESCRIPTION, null));
			assertEquals("agentUrl must not be null or blank", ex.getMessage());
		}

		@Test
		@DisplayName("should throw IllegalArgumentException when agentUrl is blank")
		void shouldThrow_whenAgentUrlIsBlank() {
			IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
					() -> new A2aStreamingTool(TEST_NAME, TEST_DESCRIPTION, "   "));
			assertEquals("agentUrl must not be null or blank", ex.getMessage());
		}

		@Test
		@DisplayName("should construct successfully with valid arguments")
		void shouldConstruct_withValidArguments() {
			A2aStreamingTool tool = new A2aStreamingTool(TEST_NAME, TEST_DESCRIPTION, TEST_URL);
			assertNotNull(tool);
		}

	}

	@Nested
	@DisplayName("ToolDefinition Tests")
	class ToolDefinitionTests {

		@Test
		@DisplayName("getToolDefinition() should return correct name")
		void shouldReturnCorrectName() {
			A2aStreamingTool tool = new A2aStreamingTool(TEST_NAME, TEST_DESCRIPTION, TEST_URL);
			assertEquals(TEST_NAME, tool.getToolDefinition().name());
		}

		@Test
		@DisplayName("getToolDefinition() should return correct description")
		void shouldReturnCorrectDescription() {
			A2aStreamingTool tool = new A2aStreamingTool(TEST_NAME, TEST_DESCRIPTION, TEST_URL);
			assertEquals(TEST_DESCRIPTION, tool.getToolDefinition().description());
		}

	}

	@Nested
	@DisplayName("ToolMetadata Tests")
	class ToolMetadataTests {

		@Test
		@DisplayName("getToolMetadata() should return non-null")
		void shouldReturnNonNull() {
			A2aStreamingTool tool = new A2aStreamingTool(TEST_NAME, TEST_DESCRIPTION, TEST_URL);
			assertNotNull(tool.getToolMetadata());
		}

	}

	@Nested
	@DisplayName("Async Behavior Tests")
	class AsyncBehaviorTests {

		@Test
		@DisplayName("isAsync() should return true (inherited from AsyncToolCallback)")
		void isAsync_shouldReturnTrue() {
			A2aStreamingTool tool = new A2aStreamingTool(TEST_NAME, TEST_DESCRIPTION, TEST_URL);
			assertTrue(tool.isAsync());
		}

	}

	@Nested
	@DisplayName("SSE Parsing Tests (extractTextFromSseData)")
	class SseParsingTests {

		@Test
		@DisplayName("should extract text from status-update with working state")
		void shouldExtractText_fromStatusUpdateWorking() {
			String json = """
					{
					  "id": "123",
					  "jsonrpc": "2.0",
					  "result": {
					    "kind": "status-update",
					    "status": {
					      "state": "working",
					      "message": {
					        "kind": "message",
					        "parts": [{"kind": "text", "text": "Thinking about it..."}]
					      }
					    }
					  }
					}""";
			String text = A2aStreamingTool.extractTextFromSseData(json);
			assertEquals("Thinking about it...", text);
		}

		@Test
		@DisplayName("should return empty for status-update with completed state")
		void shouldReturnEmpty_forStatusUpdateCompleted() {
			String json = """
					{
					  "id": "123",
					  "jsonrpc": "2.0",
					  "result": {
					    "kind": "status-update",
					    "status": {
					      "state": "completed"
					    }
					  }
					}""";
			String text = A2aStreamingTool.extractTextFromSseData(json);
			assertEquals("", text);
		}

		@Test
		@DisplayName("should return empty for status-update with processing state")
		void shouldReturnEmpty_forStatusUpdateProcessing() {
			String json = """
					{
					  "id": "123",
					  "jsonrpc": "2.0",
					  "result": {
					    "kind": "status-update",
					    "status": {
					      "state": "processing"
					    }
					  }
					}""";
			String text = A2aStreamingTool.extractTextFromSseData(json);
			assertEquals("", text);
		}

		@Test
		@DisplayName("should return empty for status-update with submitted state")
		void shouldReturnEmpty_forStatusUpdateSubmitted() {
			String json = """
					{
					  "id": "123",
					  "jsonrpc": "2.0",
					  "result": {
					    "kind": "status-update",
					    "status": {
					      "state": "submitted"
					    }
					  }
					}""";
			String text = A2aStreamingTool.extractTextFromSseData(json);
			assertEquals("", text);
		}

		@Test
		@DisplayName("should return empty for status-update with failed state")
		void shouldReturnEmpty_forStatusUpdateFailed() {
			String json = """
					{
					  "id": "123",
					  "jsonrpc": "2.0",
					  "result": {
					    "kind": "status-update",
					    "status": {
					      "state": "failed"
					    }
					  }
					}""";
			String text = A2aStreamingTool.extractTextFromSseData(json);
			assertEquals("", text);
		}

		@Test
		@DisplayName("should extract text from artifact-update with single part")
		void shouldExtractText_fromArtifactUpdateSinglePart() {
			String json = """
					{
					  "id": "123",
					  "jsonrpc": "2.0",
					  "result": {
					    "kind": "artifact-update",
					    "artifact": {
					      "parts": [{"kind": "text", "text": "Here is the result."}]
					    }
					  }
					}""";
			String text = A2aStreamingTool.extractTextFromSseData(json);
			assertEquals("Here is the result.", text);
		}

		@Test
		@DisplayName("should concatenate text from artifact-update with multiple parts")
		void shouldConcatenateText_fromArtifactUpdateMultipleParts() {
			String json = """
					{
					  "id": "123",
					  "jsonrpc": "2.0",
					  "result": {
					    "kind": "artifact-update",
					    "artifact": {
					      "parts": [
					        {"kind": "text", "text": "Part 1. "},
					        {"kind": "text", "text": "Part 2."}
					      ]
					    }
					  }
					}""";
			String text = A2aStreamingTool.extractTextFromSseData(json);
			assertEquals("Part 1. Part 2.", text);
		}

		@Test
		@DisplayName("should return empty for artifact-update with empty parts")
		void shouldReturnEmpty_forArtifactUpdateEmptyParts() {
			String json = """
					{
					  "id": "123",
					  "jsonrpc": "2.0",
					  "result": {
					    "kind": "artifact-update",
					    "artifact": {
					      "parts": []
					    }
					  }
					}""";
			String text = A2aStreamingTool.extractTextFromSseData(json);
			assertEquals("", text);
		}

		@Test
		@DisplayName("should return null when result is missing")
		void shouldReturnNull_whenResultIsMissing() {
			String json = """
					{
					  "id": "123",
					  "jsonrpc": "2.0"
					}""";
			String text = A2aStreamingTool.extractTextFromSseData(json);
			assertNull(text);
		}

		@Test
		@DisplayName("should extract last part text from status-update working with multiple parts")
		void shouldExtractLastPart_fromStatusUpdateWorkingMultipleParts() {
			String json = """
					{
					  "id": "123",
					  "jsonrpc": "2.0",
					  "result": {
					    "kind": "status-update",
					    "status": {
					      "state": "working",
					      "message": {
					        "kind": "message",
					        "parts": [
					          {"kind": "text", "text": "First part"},
					          {"kind": "text", "text": "Last part"}
					        ]
					      }
					    }
					  }
					}""";
			String text = A2aStreamingTool.extractTextFromSseData(json);
			assertEquals("Last part", text);
		}

	}

	@Nested
	@DisplayName("extractResponseText Static Method Tests")
	class ExtractResponseTextTests {

		@Test
		@DisplayName("should return null for null result")
		void shouldReturnNull_forNullResult() {
			assertNull(A2aStreamingTool.extractResponseText(null));
		}

		@Test
		@DisplayName("should return empty for unknown kind")
		void shouldReturnEmpty_forUnknownKind() {
			Map<String, Object> result = Map.of("kind", "unknown-event");
			assertEquals("", A2aStreamingTool.extractResponseText(result));
		}

		@Test
		@DisplayName("should return empty for status-update with canceled state")
		void shouldReturnEmpty_forCanceledState() {
			Map<String, Object> result = Map.of("kind", "status-update", "status", Map.of("state", "canceled"));
			assertEquals("", A2aStreamingTool.extractResponseText(result));
		}

	}

	@Nested
	@DisplayName("buildStreamingRequest Tests")
	class BuildStreamingRequestTests {

		@Test
		@DisplayName("should produce valid JSON-RPC with message/stream method")
		@SuppressWarnings("unchecked")
		void shouldProduceValidJsonRpc() {
			String request = A2aStreamingTool.buildStreamingRequest("What is the weather?");
			Map<String, Object> parsed = JSON.parseObject(request, new TypeReference<Map<String, Object>>() {
			});

			assertEquals("2.0", parsed.get("jsonrpc"));
			assertEquals("message/stream", parsed.get("method"));
			assertNotNull(parsed.get("id"));

			Map<String, Object> params = (Map<String, Object>) parsed.get("params");
			assertNotNull(params);

			Map<String, Object> message = (Map<String, Object>) params.get("message");
			assertNotNull(message);
			assertEquals("message", message.get("kind"));
			assertEquals("user", message.get("role"));
			assertNotNull(message.get("messageId"));

			List<Map<String, Object>> parts = (List<Map<String, Object>>) message.get("parts");
			assertNotNull(parts);
			assertEquals(1, parts.size());
			assertEquals("text", parts.get(0).get("kind"));
			assertEquals("What is the weather?", parts.get(0).get("text"));
		}

		@Test
		@DisplayName("should include arguments as text in the message parts")
		@SuppressWarnings("unchecked")
		void shouldIncludeArgumentsAsText() {
			String args = "{\"query\": \"test\"}";
			String request = A2aStreamingTool.buildStreamingRequest(args);
			Map<String, Object> parsed = JSON.parseObject(request, new TypeReference<Map<String, Object>>() {
			});

			Map<String, Object> params = (Map<String, Object>) parsed.get("params");
			Map<String, Object> message = (Map<String, Object>) params.get("message");
			List<Map<String, Object>> parts = (List<Map<String, Object>>) message.get("parts");

			assertEquals(args, parts.get(0).get("text"));
		}

	}

	@Nested
	@DisplayName("call(String) Delegation Tests")
	class CallDelegationTests {

		@Test
		@DisplayName("call(String) should not throw NPE for non-null input")
		void callString_shouldNotThrowNPE() {
			// This will fail with a connection error (no server running) but should
			// NOT throw NPE — the delegation to call(String, ToolContext) works
			A2aStreamingTool tool = new A2aStreamingTool(TEST_NAME, TEST_DESCRIPTION, TEST_URL);
			// We expect a RuntimeException wrapping a connection error, not NPE
			Exception ex = assertThrows(Exception.class, () -> tool.call("test input"));
			assertNotNull(ex);
			// Verify it's not an NPE — it should be a connection/HTTP error
			assertTrue(!(ex instanceof NullPointerException),
					"Should not throw NullPointerException, got: " + ex.getClass().getSimpleName());
		}

	}

}

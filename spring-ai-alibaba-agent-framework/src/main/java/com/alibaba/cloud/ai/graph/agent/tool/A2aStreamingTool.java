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
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.ContentType;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;
import org.springframework.lang.NonNull;
import reactor.core.publisher.Flux;
import reactor.core.scheduler.Schedulers;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A {@link StreamingToolCallback} implementation that wraps a remote A2A (Agent-to-Agent)
 * endpoint, calling it via HTTP SSE to obtain streaming text chunks.
 *
 * <p>
 * This tool bridges the A2A protocol's streaming response format with the
 * {@link StreamingToolCallback} interface, making remote A2A agents available as tools
 * that an LLM can invoke. The LLM receives the full accumulated text (via the inherited
 * {@code call()}/{@code callAsync()} path), while subscribers of
 * {@link #callStreaming(String, ToolContext)} receive real-time text chunks suitable for
 * UX streaming.
 * </p>
 *
 * <p>
 * The A2A SSE response is parsed according to the A2A protocol:
 * </p>
 * <ul>
 * <li>{@code status-update} with state {@code "working"} — extract text from the last
 * message part</li>
 * <li>{@code artifact-update} — extract text from all artifact parts</li>
 * <li>Other status states (completed, processing, failed, submitted, canceled) — skipped</li>
 * </ul>
 *
 * @author disaster
 * @since 1.0.0
 * @see StreamingToolCallback
 */
public class A2aStreamingTool implements StreamingToolCallback {

	private final String name;

	private final String description;

	private final String agentUrl;

	private final ToolDefinition toolDefinition;

	/**
	 * Creates a new A2aStreamingTool.
	 * @param name the tool name (must not be null or blank)
	 * @param description the tool description (must not be null or blank)
	 * @param agentUrl the full URL of the remote A2A agent endpoint (must not be null or
	 * blank)
	 * @throws IllegalArgumentException if any argument is null or blank
	 */
	public A2aStreamingTool(String name, String description, String agentUrl) {
		if (name == null || name.isBlank()) {
			throw new IllegalArgumentException("name must not be null or blank");
		}
		if (description == null || description.isBlank()) {
			throw new IllegalArgumentException("description must not be null or blank");
		}
		if (agentUrl == null || agentUrl.isBlank()) {
			throw new IllegalArgumentException("agentUrl must not be null or blank");
		}
		this.name = name;
		this.description = description;
		this.agentUrl = agentUrl;
		this.toolDefinition = ToolDefinition.builder()
			.name(name)
			.description(description)
			.inputSchema("{}")
			.build();
	}

	@Override
	public ToolDefinition getToolDefinition() {
		return this.toolDefinition;
	}

	@Override
	public ToolMetadata getToolMetadata() {
		return ToolMetadata.builder().build();
	}

	@Override
	public String call(String toolInput) {
		return call(toolInput, new ToolContext(Map.of()));
	}

	@NonNull
	@Override
	public Flux<String> callStreaming(String arguments, ToolContext context) {
		return Flux.<String>create(sink -> {
			try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
				String requestPayload = buildStreamingRequest(arguments);

				HttpPost post = new HttpPost(agentUrl);
				post.setHeader("Content-Type", "application/json");
				post.setHeader("Accept", "text/event-stream");
				post.setEntity(new StringEntity(requestPayload, ContentType.APPLICATION_JSON));

				try (CloseableHttpResponse response = httpClient.execute(post)) {
					int statusCode = response.getStatusLine().getStatusCode();
					if (statusCode != 200) {
						sink.error(new RuntimeException("A2A HTTP request failed, status: " + statusCode));
						return;
					}

					var entity = response.getEntity();
					if (entity == null) {
						sink.error(new RuntimeException("A2A response entity is null"));
						return;
					}

					try (BufferedReader reader = new BufferedReader(
							new InputStreamReader(entity.getContent(), StandardCharsets.UTF_8))) {
						String line;
						while ((line = reader.readLine()) != null) {
							if (sink.isCancelled()) {
								break;
							}
							String trimmed = line.trim();
							if (!trimmed.startsWith("data:")) {
								continue;
							}
							String jsonContent = trimmed.substring(5).trim();
							if ("[DONE]".equals(jsonContent)) {
								break;
							}
							try {
								String text = extractTextFromSseData(jsonContent);
								if (text != null && !text.isEmpty()) {
									sink.next(text);
								}
							}
							catch (Exception ignore) {
								// Skip unparseable SSE data lines
							}
						}
					}
				}
				sink.complete();
			}
			catch (Exception e) {
				sink.error(e);
			}
		}).subscribeOn(Schedulers.boundedElastic());
	}

	/**
	 * Builds the JSON-RPC {@code message/stream} request payload.
	 * @param arguments the text arguments to send as the message content
	 * @return JSON string representing the JSON-RPC request
	 */
	static String buildStreamingRequest(String arguments) {
		String id = UUID.randomUUID().toString();
		String messageId = UUID.randomUUID().toString().replace("-", "");

		Map<String, Object> part = Map.of("kind", "text", "text", arguments);

		Map<String, Object> message = new HashMap<>();
		message.put("kind", "message");
		message.put("messageId", messageId);
		message.put("parts", List.of(part));
		message.put("role", "user");

		Map<String, Object> params = new HashMap<>();
		params.put("message", message);

		Map<String, Object> root = new HashMap<>();
		root.put("id", id);
		root.put("jsonrpc", "2.0");
		root.put("method", "message/stream");
		root.put("params", params);

		return JSON.toJSONString(root);
	}

	/**
	 * Extracts text from a single SSE {@code data:} JSON payload following the A2A
	 * protocol.
	 *
	 * <p>
	 * This mirrors the parsing logic in
	 * {@code A2aNodeActionWithConfig.extractResponseText()}, handling:
	 * </p>
	 * <ul>
	 * <li>{@code status-update} with {@code "working"} state — text from last message
	 * part</li>
	 * <li>{@code artifact-update} — text from all artifact parts</li>
	 * <li>Other status states — returns null (skip)</li>
	 * </ul>
	 * @param jsonContent the JSON content from the SSE data line
	 * @return the extracted text, or null if the event should be skipped
	 */
	@SuppressWarnings("unchecked")
	static String extractTextFromSseData(String jsonContent) {
		Map<String, Object> parsed = JSON.parseObject(jsonContent, new TypeReference<Map<String, Object>>() {
		});
		Map<String, Object> result = (Map<String, Object>) parsed.get("result");
		if (result == null) {
			return null;
		}
		return extractResponseText(result);
	}

	/**
	 * Extracts response text from a parsed A2A result object.
	 *
	 * <p>
	 * This is a reusable static method that mirrors
	 * {@code A2aNodeActionWithConfig.extractResponseText()} for the streaming-relevant
	 * cases.
	 * </p>
	 * @param result the parsed result map from the A2A JSON-RPC response
	 * @return the extracted text, or empty string if the event should be skipped
	 */
	@SuppressWarnings("unchecked")
	static String extractResponseText(Map<String, Object> result) {
		if (result == null) {
			return null;
		}

		String kind = (String) result.get("kind");

		if ("status-update".equals(kind)) {
			Map<String, Object> status = (Map<String, Object>) result.get("status");
			if (status == null) {
				return "";
			}
			String state = (String) status.get("state");
			if (!"working".equals(state)) {
				// Only emit text for "working" state; skip completed, processing,
				// failed, submitted, canceled
				return "";
			}
			Map<String, Object> message = (Map<String, Object>) status.get("message");
			if (message != null && message.containsKey("parts")) {
				List<Object> parts = (List<Object>) message.get("parts");
				if (parts != null && !parts.isEmpty()) {
					Map<String, Object> lastPart = (Map<String, Object>) parts.get(parts.size() - 1);
					if (lastPart != null) {
						String text = (String) lastPart.get("text");
						return text != null ? text : "";
					}
				}
			}
			return "";
		}

		if ("artifact-update".equals(kind)) {
			Map<String, Object> artifact = (Map<String, Object>) result.get("artifact");
			if (artifact != null && artifact.containsKey("parts")) {
				List<Object> parts = (List<Object>) artifact.get("parts");
				if (parts != null && !parts.isEmpty()) {
					StringBuilder sb = new StringBuilder();
					for (Object part : parts) {
						if (part instanceof Map) {
							String text = (String) ((Map<String, Object>) part).get("text");
							if (text != null) {
								sb.append(text);
							}
						}
					}
					return sb.toString();
				}
			}
			return "";
		}

		// For unknown kinds, return empty
		return "";
	}

}

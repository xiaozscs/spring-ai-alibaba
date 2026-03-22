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

import org.springframework.context.ApplicationEvent;

import java.util.Objects;

/**
 * Application event published when a {@link StreamingToolCallback} emits a text chunk
 * during tool execution.
 *
 * <p>
 * This event is intended to be published via {@link org.springframework.context.ApplicationEventPublisher}
 * by the agent tool node, allowing SSE controllers or other listeners to push streaming
 * chunks to the client in real time.
 * </p>
 *
 * @author disaster
 * @since 1.0.0
 * @see StreamingToolCallback
 * @see ApplicationEvent
 */
public class ToolStreamingChunkEvent extends ApplicationEvent {

	private final String toolCallId;

	private final String chunkText;

	private final String agentName;

	/**
	 * Creates a new {@code ToolStreamingChunkEvent}.
	 * @param source the object on which the event initially occurred (never {@code null})
	 * @param toolCallId the identifier of the tool call that produced this chunk (must
	 * not be {@code null})
	 * @param chunkText the text chunk emitted by the streaming tool (must not be
	 * {@code null})
	 * @param agentName the name of the agent executing the tool, or {@code null} if
	 * unknown
	 */
	public ToolStreamingChunkEvent(Object source, String toolCallId, String chunkText, String agentName) {
		super(source);
		this.toolCallId = Objects.requireNonNull(toolCallId, "toolCallId must not be null");
		this.chunkText = Objects.requireNonNull(chunkText, "chunkText must not be null");
		this.agentName = agentName;
	}

	/**
	 * Returns the identifier of the tool call that produced this chunk.
	 * @return the tool call ID, never {@code null}
	 */
	public String getToolCallId() {
		return toolCallId;
	}

	/**
	 * Returns the text chunk emitted by the streaming tool.
	 * @return the chunk text, never {@code null}
	 */
	public String getChunkText() {
		return chunkText;
	}

	/**
	 * Returns the name of the agent executing the tool, or {@code null} if unknown.
	 * @return the agent name, or {@code null}
	 */
	public String getAgentName() {
		return agentName;
	}

	@Override
	public String toString() {
		return "ToolStreamingChunkEvent{" + "toolCallId='" + toolCallId + '\'' + ", chunkText='" + chunkText + '\''
				+ ", agentName='" + agentName + '\'' + ", source=" + getSource() + '}';
	}

}

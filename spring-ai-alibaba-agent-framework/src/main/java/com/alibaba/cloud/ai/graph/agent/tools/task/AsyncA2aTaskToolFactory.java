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
package com.alibaba.cloud.ai.graph.agent.tools.task;

import com.alibaba.cloud.ai.graph.agent.a2a.A2aRemoteAgent;
import org.springframework.ai.tool.ToolCallback;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Factory that creates paired {@code (start_{domain}_task, get_{domain}_result)}
 * {@link ToolCallback} instances for a given A2A sub-domain agent.
 *
 * <p>
 * This is the main integration point for wiring up Approach 5 tools into an agent. For
 * example, to wire four domain agents (campaign, audience, creative, inventory) into a
 * {@code ReactAgent}, call {@link #createPairs} with the agent map and descriptions.
 *
 * <p>
 * Domain name validation: must start with a lowercase letter, followed by zero or more
 * lowercase letters or underscores ({@code [a-z][a-z_]*}). Digits are excluded to ensure
 * clean, unambiguous tool names (e.g., avoiding {@code start_v2_task} ambiguity).
 * Leading underscores are excluded to prevent degenerate names like {@code _invalid}.
 *
 * @author Spring AI Alibaba
 */
public class AsyncA2aTaskToolFactory {

	private static final Pattern VALID_DOMAIN = Pattern.compile("[a-z][a-z_]*");

	private final AsyncTaskRegistry registry;

	/**
	 * Creates a new {@code AsyncA2aTaskToolFactory}.
	 * @param registry the shared task registry; must not be {@code null}
	 * @throws NullPointerException if {@code registry} is {@code null}
	 */
	public AsyncA2aTaskToolFactory(final AsyncTaskRegistry registry) {
		this.registry = Objects.requireNonNull(registry, "registry must not be null");
	}

	/**
	 * Creates a pair of {@link ToolCallback}s for the given A2A agent:
	 * <ul>
	 * <li>{@code "start_{domainName}_task"} – {@link AsyncA2aTaskTool}</li>
	 * <li>{@code "get_{domainName}_result"} – {@link GetTaskResultTool}</li>
	 * </ul>
	 * @param domainName e.g. {@code "campaign"}, {@code "audience"}, {@code "creative"},
	 * {@code "inventory"}. Must be non-null and match {@code [a-z][a-z_]*} (starts with
	 * a lowercase letter; digits and leading underscores are not permitted).
	 * @param description human-readable description of what this domain agent does
	 * @param remoteAgent the A2A remote agent to delegate to
	 * @return list with exactly 2 elements: {@code [startTool, resultTool]}
	 * @throws IllegalArgumentException if {@code domainName} is null, empty, or does not
	 * match {@code [a-z][a-z_]*}
	 * @throws NullPointerException if {@code remoteAgent} is {@code null}
	 */
	public List<ToolCallback> createPair(final String domainName, final String description,
			final A2aRemoteAgent remoteAgent) {
		validateDomainName(domainName);
		Objects.requireNonNull(remoteAgent, "remoteAgent must not be null");

		final String startName = "start_" + domainName + "_task";
		final String startDescription = "Start " + description + " task asynchronously. Returns a task_id.";

		final String resultName = "get_" + domainName + "_result";
		final String resultDescription = "Retrieve the " + description + " task result by task_id. Blocks until complete.";

		final AsyncA2aTaskTool startTool = new AsyncA2aTaskTool(startName, startDescription, remoteAgent, registry);
		final GetTaskResultTool resultTool = new GetTaskResultTool(resultName, resultDescription, registry);

		return List.of(startTool.asToolCallback(), resultTool.asToolCallback());
	}

	/**
	 * Creates pairs for multiple domains at once.
	 * @param agents map of domain name to {@link A2aRemoteAgent}
	 * @param descriptions map of domain name to human-readable description; may be
	 * {@code null} or empty. Uses a default description if a domain name is missing.
	 * @return list with {@code 2 * agents.size()} elements, alternating start/result
	 * pairs in iteration order of {@code agents}
	 * @throws IllegalArgumentException if any domain name is invalid
	 * @throws NullPointerException if {@code agents} is {@code null}, or if any value in
	 * the {@code agents} map is {@code null}
	 */
	public List<ToolCallback> createPairs(final Map<String, A2aRemoteAgent> agents,
			final Map<String, String> descriptions) {
		Objects.requireNonNull(agents, "agents must not be null");

		final Map<String, String> descMap = descriptions != null ? descriptions : Map.of();
		final List<ToolCallback> result = new ArrayList<>(agents.size() * 2);

		for (final Map.Entry<String, A2aRemoteAgent> entry : agents.entrySet()) {
			final String domainName = entry.getKey();
			final String description = descMap.getOrDefault(domainName, domainName + " agent");
			result.addAll(createPair(domainName, description, entry.getValue()));
		}

		return result;
	}

	// -----------------------------------------------------------------------
	// private helpers
	// -----------------------------------------------------------------------

	private static void validateDomainName(final String domainName) {
		if (domainName == null || domainName.isEmpty()) {
			throw new IllegalArgumentException("domainName must not be null or empty");
		}
		if (!VALID_DOMAIN.matcher(domainName).matches()) {
			throw new IllegalArgumentException(
					"domainName must start with a lowercase letter and contain only lowercase letters and underscores"
							+ " ([a-z][a-z_]*), but was: '" + domainName + "'");
		}
	}

}

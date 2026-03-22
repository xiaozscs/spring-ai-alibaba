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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/**
 * Unit tests for {@link AsyncA2aTaskToolFactory}.
 */
class AsyncA2aTaskToolFactoryTest {

	private AsyncTaskRegistry registry;

	private A2aRemoteAgent remoteAgent;

	@BeforeEach
	void setUp() {
		registry = new AsyncTaskRegistry(Duration.ofMinutes(1));
		remoteAgent = mock(A2aRemoteAgent.class);
	}

	// -----------------------------------------------------------------------
	// Constructor validation
	// -----------------------------------------------------------------------

	@Test
	void constructor_rejectsNullRegistry() {
		assertThatThrownBy(() -> new AsyncA2aTaskToolFactory(null)).isInstanceOf(NullPointerException.class);
	}

	// -----------------------------------------------------------------------
	// createPair – happy path
	// -----------------------------------------------------------------------

	@Test
	void createPair_returnsExactlyTwoTools() {
		AsyncA2aTaskToolFactory factory = new AsyncA2aTaskToolFactory(registry);

		List<ToolCallback> pair = factory.createPair("campaign", "campaign planning", remoteAgent);

		assertThat(pair).hasSize(2);
	}

	@Test
	void createPair_startToolHasCorrectName() {
		AsyncA2aTaskToolFactory factory = new AsyncA2aTaskToolFactory(registry);

		List<ToolCallback> pair = factory.createPair("campaign", "campaign planning", remoteAgent);

		ToolCallback startTool = pair.get(0);
		assertThat(startTool.getToolDefinition().name()).isEqualTo("start_campaign_task");
	}

	@Test
	void createPair_resultToolHasCorrectName() {
		AsyncA2aTaskToolFactory factory = new AsyncA2aTaskToolFactory(registry);

		List<ToolCallback> pair = factory.createPair("campaign", "campaign planning", remoteAgent);

		ToolCallback resultTool = pair.get(1);
		assertThat(resultTool.getToolDefinition().name()).isEqualTo("get_campaign_result");
	}

	@Test
	void createPair_startToolHasCorrectDescription() {
		AsyncA2aTaskToolFactory factory = new AsyncA2aTaskToolFactory(registry);

		List<ToolCallback> pair = factory.createPair("audience", "audience segmentation", remoteAgent);

		ToolCallback startTool = pair.get(0);
		assertThat(startTool.getToolDefinition().description())
			.isEqualTo("Start audience segmentation task asynchronously. Returns a task_id.");
	}

	@Test
	void createPair_resultToolHasCorrectDescription() {
		AsyncA2aTaskToolFactory factory = new AsyncA2aTaskToolFactory(registry);

		List<ToolCallback> pair = factory.createPair("audience", "audience segmentation", remoteAgent);

		ToolCallback resultTool = pair.get(1);
		assertThat(resultTool.getToolDefinition().description())
			.isEqualTo("Retrieve the audience segmentation task result by task_id. Blocks until complete.");
	}

	@Test
	void createPair_underscoreInDomainNameIsAllowed() {
		AsyncA2aTaskToolFactory factory = new AsyncA2aTaskToolFactory(registry);

		List<ToolCallback> pair = factory.createPair("ad_creative", "ad creative generation", remoteAgent);

		assertThat(pair).hasSize(2);
		assertThat(pair.get(0).getToolDefinition().name()).isEqualTo("start_ad_creative_task");
		assertThat(pair.get(1).getToolDefinition().name()).isEqualTo("get_ad_creative_result");
	}

	// -----------------------------------------------------------------------
	// createPair – domain name validation
	// -----------------------------------------------------------------------

	@Test
	void createPair_rejectsNullDomainName() {
		AsyncA2aTaskToolFactory factory = new AsyncA2aTaskToolFactory(registry);

		assertThatThrownBy(() -> factory.createPair(null, "some description", remoteAgent))
			.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void createPair_rejectsEmptyDomainName() {
		AsyncA2aTaskToolFactory factory = new AsyncA2aTaskToolFactory(registry);

		assertThatThrownBy(() -> factory.createPair("", "some description", remoteAgent))
			.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void createPair_rejectsMixedCaseDomainName() {
		AsyncA2aTaskToolFactory factory = new AsyncA2aTaskToolFactory(registry);

		assertThatThrownBy(() -> factory.createPair("Campaign", "campaign planning", remoteAgent))
			.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void createPair_rejectsDomainNameWithSpaces() {
		AsyncA2aTaskToolFactory factory = new AsyncA2aTaskToolFactory(registry);

		assertThatThrownBy(() -> factory.createPair("my domain", "some description", remoteAgent))
			.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void createPair_rejectsDomainNameWithNumbers() {
		AsyncA2aTaskToolFactory factory = new AsyncA2aTaskToolFactory(registry);

		assertThatThrownBy(() -> factory.createPair("campaign2", "campaign planning", remoteAgent))
			.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void createPair_rejectsDomainNameWithHyphen() {
		AsyncA2aTaskToolFactory factory = new AsyncA2aTaskToolFactory(registry);

		assertThatThrownBy(() -> factory.createPair("my-domain", "some description", remoteAgent))
			.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void createPair_rejectsLeadingUnderscore() {
		AsyncA2aTaskToolFactory factory = new AsyncA2aTaskToolFactory(registry);

		assertThatThrownBy(() -> factory.createPair("_invalid", "some description", remoteAgent))
			.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void createPair_rejectsSoloUnderscore() {
		AsyncA2aTaskToolFactory factory = new AsyncA2aTaskToolFactory(registry);

		assertThatThrownBy(() -> factory.createPair("_", "some description", remoteAgent))
			.isInstanceOf(IllegalArgumentException.class);
	}

	// -----------------------------------------------------------------------
	// createPairs – multiple domains
	// -----------------------------------------------------------------------

	@Test
	void createPairs_returnsCorrectNumberOfTools() {
		AsyncA2aTaskToolFactory factory = new AsyncA2aTaskToolFactory(registry);

		Map<String, A2aRemoteAgent> agents = new LinkedHashMap<>();
		agents.put("campaign", remoteAgent);
		agents.put("audience", mock(A2aRemoteAgent.class));
		agents.put("creative", mock(A2aRemoteAgent.class));

		List<ToolCallback> tools = factory.createPairs(agents, Map.of());

		assertThat(tools).hasSize(6); // 2 per domain × 3 domains
	}

	@Test
	void createPairs_allToolsHaveCorrectNames() {
		AsyncA2aTaskToolFactory factory = new AsyncA2aTaskToolFactory(registry);

		Map<String, A2aRemoteAgent> agents = new LinkedHashMap<>();
		agents.put("campaign", remoteAgent);
		agents.put("inventory", mock(A2aRemoteAgent.class));

		List<ToolCallback> tools = factory.createPairs(agents, Map.of());

		List<String> names = tools.stream().map(t -> t.getToolDefinition().name()).toList();
		assertThat(names).containsExactly("start_campaign_task", "get_campaign_result", "start_inventory_task",
				"get_inventory_result");
	}

	@Test
	void createPairs_usesProvidedDescriptions() {
		AsyncA2aTaskToolFactory factory = new AsyncA2aTaskToolFactory(registry);

		Map<String, A2aRemoteAgent> agents = Map.of("campaign", remoteAgent);
		Map<String, String> descriptions = Map.of("campaign", "marketing campaign optimization");

		List<ToolCallback> tools = factory.createPairs(agents, descriptions);

		assertThat(tools.get(0).getToolDefinition().description())
			.isEqualTo("Start marketing campaign optimization task asynchronously. Returns a task_id.");
	}

	@Test
	void createPairs_usesDefaultDescriptionWhenMissing() {
		AsyncA2aTaskToolFactory factory = new AsyncA2aTaskToolFactory(registry);

		Map<String, A2aRemoteAgent> agents = Map.of("campaign", remoteAgent);
		// Empty descriptions map → should use a non-null default
		List<ToolCallback> tools = factory.createPairs(agents, Map.of());

		// Should not throw; descriptions should be non-null
		assertThat(tools.get(0).getToolDefinition().description()).isNotNull().isNotEmpty();
		assertThat(tools.get(1).getToolDefinition().description()).isNotNull().isNotEmpty();
	}

	@Test
	void createPairs_handlesNullDescriptionsMap() {
		AsyncA2aTaskToolFactory factory = new AsyncA2aTaskToolFactory(registry);

		Map<String, A2aRemoteAgent> agents = Map.of("campaign", remoteAgent);
		// null descriptions map → should use a non-null default
		List<ToolCallback> tools = factory.createPairs(agents, null);

		assertThat(tools).hasSize(2);
		assertThat(tools.get(0).getToolDefinition().description()).isNotNull().isNotEmpty();
	}

}

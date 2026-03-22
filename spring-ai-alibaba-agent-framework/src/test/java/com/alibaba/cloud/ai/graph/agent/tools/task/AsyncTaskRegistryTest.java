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

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests for {@link AsyncTaskRegistry}.
 */
class AsyncTaskRegistryTest {

	private AsyncTaskRegistry registry;

	@BeforeEach
	void setUp() {
		registry = new AsyncTaskRegistry();
	}

	@Test
	void registerAndGetReturnsEntry() {
		Flux<String> flux = Flux.just("chunk1", "chunk2");
		CompletableFuture<String> future = new CompletableFuture<>();

		registry.register("task-1", flux, future);

		Optional<AsyncTaskRegistry.TaskEntry> entry = registry.get("task-1");
		assertThat(entry).isPresent();
		assertThat(entry.get().resultFuture()).isSameAs(future);
	}

	@Test
	void getUnknownTaskReturnsEmpty() {
		Optional<AsyncTaskRegistry.TaskEntry> entry = registry.get("nonexistent");
		assertThat(entry).isEmpty();
	}

	@Test
	void chunkFluxIsReplayedForLateSubscribers() {
		Flux<String> source = Flux.just("a", "b", "c");
		CompletableFuture<String> future = new CompletableFuture<>();

		registry.register("task-2", source, future);

		AsyncTaskRegistry.TaskEntry entry = registry.get("task-2").orElseThrow();

		// First subscriber collects all
		List<String> first = entry.chunkFlux().collectList().block(Duration.ofSeconds(3));
		assertThat(first).containsExactly("a", "b", "c");

		// Late subscriber still gets all chunks (replay)
		List<String> second = entry.chunkFlux().collectList().block(Duration.ofSeconds(3));
		assertThat(second).containsExactly("a", "b", "c");
	}

	@Test
	void awaitResultReturnsResultWhenFutureCompletes() {
		Flux<String> flux = Flux.just("chunk");
		CompletableFuture<String> future = new CompletableFuture<>();

		registry.register("task-3", flux, future);
		future.complete("final result");

		String result = registry.awaitResult("task-3", Duration.ofSeconds(5));
		assertThat(result).isEqualTo("final result");
	}

	@Test
	void awaitResultReturnsErrorStringWhenFutureFailsExceptionally() {
		Flux<String> flux = Flux.just("chunk");
		CompletableFuture<String> future = new CompletableFuture<>();

		registry.register("task-4", flux, future);
		future.completeExceptionally(new RuntimeException("something went wrong"));

		String result = registry.awaitResult("task-4", Duration.ofSeconds(5));
		assertThat(result).isEqualTo("Error: something went wrong");
	}

	@Test
	void awaitResultThrowsRuntimeExceptionOnTimeout() {
		Flux<String> flux = Flux.just("chunk");
		CompletableFuture<String> neverCompletes = new CompletableFuture<>();

		registry.register("task-5", flux, neverCompletes);

		assertThatThrownBy(() -> registry.awaitResult("task-5", Duration.ofMillis(100)))
			.isInstanceOf(RuntimeException.class)
			.cause()
			.isInstanceOf(java.util.concurrent.TimeoutException.class);
	}

	@Test
	void awaitResultThrowsIllegalArgumentExceptionForUnknownTaskId() {
		assertThatThrownBy(() -> registry.awaitResult("unknown-task", Duration.ofSeconds(1)))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("unknown-task");
	}

	@Test
	void removeDeletesEntry() {
		Flux<String> flux = Flux.just("chunk");
		CompletableFuture<String> future = new CompletableFuture<>();

		registry.register("task-6", flux, future);
		assertThat(registry.get("task-6")).isPresent();

		registry.remove("task-6");
		assertThat(registry.get("task-6")).isEmpty();
	}

	@Test
	void ttlEvictsOldEntries() throws InterruptedException {
		// Use a very short TTL and a very short eviction interval
		AsyncTaskRegistry shortTtlRegistry = new AsyncTaskRegistry(Duration.ofMillis(100));

		Flux<String> flux = Flux.just("chunk");
		CompletableFuture<String> future = new CompletableFuture<>();
		shortTtlRegistry.register("task-ttl", flux, future);

		assertThat(shortTtlRegistry.get("task-ttl")).isPresent();

		// Wait long enough for the eviction to run (TTL=100ms, scheduler runs every second by default,
		// but we test after registeredAt check)
		Thread.sleep(200);

		// Force eviction by creating a registry that uses a very short schedule
		// Since the scheduler runs every minute by default, we test the eviction logic via a test-friendly constructor
		// Manually trigger eviction via reflection or package-visible method
		shortTtlRegistry.evictExpired();

		assertThat(shortTtlRegistry.get("task-ttl")).isEmpty();
	}

	@Test
	void customTtlConstructorIsUsable() {
		AsyncTaskRegistry custom = new AsyncTaskRegistry(Duration.ofHours(1));
		Flux<String> flux = Flux.just("x");
		CompletableFuture<String> future = CompletableFuture.completedFuture("done");
		custom.register("t1", flux, future);
		assertThat(custom.get("t1")).isPresent();
	}

	@Test
	void registerMultipleTasksAreIndependent() {
		var future1 = new CompletableFuture<String>();
		var future2 = new CompletableFuture<String>();
		registry.register("a", Flux.just("1"), future1);
		registry.register("b", Flux.just("2"), future2);

		future1.complete("result-a");
		future2.complete("result-b");

		assertThat(registry.awaitResult("a", Duration.ofSeconds(2))).isEqualTo("result-a");
		assertThat(registry.awaitResult("b", Duration.ofSeconds(2))).isEqualTo("result-b");
	}

	@Test
	void chunkFluxFromMultipleItemsCollectedCorrectly() {
		List<String> chunks = new ArrayList<>();
		for (int i = 0; i < 10; i++) {
			chunks.add("chunk-" + i);
		}
		Flux<String> flux = Flux.fromIterable(chunks);
		CompletableFuture<String> future = CompletableFuture.completedFuture("aggregated");

		registry.register("task-multi", flux, future);

		AsyncTaskRegistry.TaskEntry entry = registry.get("task-multi").orElseThrow();
		List<String> collected = entry.chunkFlux().collectList().block(Duration.ofSeconds(3));
		assertThat(collected).isEqualTo(chunks);
	}

}

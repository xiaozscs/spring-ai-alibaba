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
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import reactor.core.publisher.Flux;

/**
 * Central registry for in-flight async A2A agent tasks.
 *
 * <p>
 * Each registered task holds a {@link Flux} of streaming text chunks (replayed so late
 * subscribers receive full history) and a {@link CompletableFuture} for the final
 * aggregated result.
 *
 * <p>
 * Entries are automatically evicted after the configured TTL (default 30 minutes). A
 * background {@link ScheduledExecutorService} checks for expired entries every minute.
 *
 * @author Spring AI Alibaba
 */
public class AsyncTaskRegistry {

	private static final Logger log = LoggerFactory.getLogger(AsyncTaskRegistry.class);

	private static final Duration DEFAULT_TTL = Duration.ofMinutes(30);

	/**
	 * Public record holding the replayed chunk flux and the result future for a task.
	 */
	public record TaskEntry(Flux<String> chunkFlux, CompletableFuture<String> resultFuture) {
	}

	/**
	 * Private record that wraps a {@link TaskEntry} with its registration timestamp for
	 * TTL-based eviction.
	 */
	private record TimedEntry(TaskEntry taskEntry, Instant registeredAt) {
	}

	private final ConcurrentHashMap<String, TimedEntry> store = new ConcurrentHashMap<>();

	private final Duration ttl;

	private final ScheduledExecutorService scheduler;

	/**
	 * Creates a registry with the default TTL of 30 minutes.
	 */
	public AsyncTaskRegistry() {
		this(DEFAULT_TTL);
	}

	/**
	 * Creates a registry with a custom TTL.
	 * @param ttl the time-to-live for task entries; must be positive
	 */
	public AsyncTaskRegistry(final Duration ttl) {
		this.ttl = ttl;
		this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
			final Thread thread = new Thread(r);
			thread.setDaemon(true);
			thread.setName("async-task-registry-eviction");
			return thread;
		});
		this.scheduler.scheduleAtFixedRate(this::evictExpired, 1, 1, TimeUnit.MINUTES);
	}

	/**
	 * Registers a new task in the registry.
	 *
	 * <p>
	 * The provided {@code chunkFlux} is converted to a replay-and-autoConnect flux so
	 * that all chunks are cached and late subscribers receive the full history.
	 * @param taskId unique identifier for the task
	 * @param chunkFlux source flux of streaming text chunks
	 * @param resultFuture future that will be completed with the final aggregated result
	 */
	public void register(final String taskId, final Flux<String> chunkFlux,
			final CompletableFuture<String> resultFuture) {
		final Flux<String> replayedFlux = chunkFlux.replay().autoConnect();
		final TaskEntry entry = new TaskEntry(replayedFlux, resultFuture);
		store.put(taskId, new TimedEntry(entry, Instant.now()));
		log.debug("Registered async task: {}", taskId);
	}

	/**
	 * Returns the {@link TaskEntry} for the given task ID, or empty if not found.
	 * @param taskId the task identifier
	 * @return an {@link Optional} containing the entry, or empty if unknown
	 */
	public Optional<TaskEntry> get(final String taskId) {
		final TimedEntry timed = store.get(taskId);
		if (timed == null) {
			return Optional.empty();
		}
		return Optional.of(timed.taskEntry());
	}

	/**
	 * Blocks until the task result is available or the timeout elapses.
	 * @param taskId the task identifier
	 * @param timeout maximum time to wait
	 * @return the result string, or {@code "Error: <message>"} if the future completed
	 * exceptionally
	 * @throws IllegalArgumentException if {@code taskId} is not registered
	 * @throws RuntimeException wrapping {@link TimeoutException} if the wait timed out
	 */
	public String awaitResult(final String taskId, final Duration timeout) {
		final TimedEntry timed = store.get(taskId);
		if (timed == null) {
			throw new IllegalArgumentException("Unknown taskId: " + taskId);
		}
		final CompletableFuture<String> future = timed.taskEntry().resultFuture();
		try {
			return future.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
		}
		catch (TimeoutException e) {
			throw new RuntimeException(e);
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new RuntimeException(e);
		}
		catch (ExecutionException e) {
			final Throwable cause = e.getCause();
			final String message = cause != null ? cause.getMessage() : e.getMessage();
			log.warn("Task {} completed exceptionally: {}", taskId, message);
			return "Error: " + message;
		}
	}

	/**
	 * Removes the entry for the given task ID from the registry.
	 * @param taskId the task identifier to remove
	 */
	public void remove(final String taskId) {
		store.remove(taskId);
		log.debug("Removed async task: {}", taskId);
	}

	/**
	 * Evicts all entries whose age exceeds the configured TTL. Called periodically by the
	 * internal scheduler, and also exposed for testing.
	 */
	void evictExpired() {
		final Instant cutoff = Instant.now().minus(ttl);
		store.entrySet().removeIf(entry -> {
			final boolean expired = entry.getValue().registeredAt().isBefore(cutoff);
			if (expired) {
				log.debug("Evicting expired async task: {}", entry.getKey());
			}
			return expired;
		});
	}

}

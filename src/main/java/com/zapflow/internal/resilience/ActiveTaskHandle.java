package com.zapflow.internal.resilience;

import com.zapflow.internal.models.LeaseKey;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Tracks a single in-flight workflow step execution on this JVM.
 *
 * <p>Stored in {@code WorkerHeartbeatManager} keyed by {@link LeaseKey} so that a
 * same-pod re-claim of an expired lease does not overwrite the stalled thread's handle.</p>
 */
public final class ActiveTaskHandle {

	private final LeaseKey leaseKey;
	private final Thread runningThread;
	private final AtomicBoolean zombieTerminated = new AtomicBoolean(false);

	// Tracked against the local JVM Clock (not Postgres NOW()) to avoid clock-skew false positives
	private volatile Instant localLeaseDeadline;

	public ActiveTaskHandle(LeaseKey leaseKey, Thread runningThread, Instant initialLeaseDeadline) {
		this.leaseKey = Objects.requireNonNull(leaseKey, "leaseKey must not be null");
		this.runningThread = Objects.requireNonNull(runningThread, "runningThread must not be null");
		this.localLeaseDeadline = Objects.requireNonNull(initialLeaseDeadline, "initialLeaseDeadline must not be null");
	}

	public ActiveTaskHandle(UUID workflowId, long fencingToken, Thread runningThread, Instant initialLeaseDeadline) {
		this(new LeaseKey(workflowId, fencingToken), runningThread, initialLeaseDeadline);
	}

	public LeaseKey leaseKey() {
		return leaseKey;
	}

	public UUID workflowId() {
		return leaseKey.workflowId();
	}

	public long fencingToken() {
		return leaseKey.fencingToken();
	}

	public Thread runningThread() {
		return runningThread;
	}

	public Instant localLeaseDeadline() {
		return localLeaseDeadline;
	}

	/**
	 * Advances the local deadline after a successful heartbeat renewal in PostgreSQL.
	 */
	public void extendLeaseDeadline(Instant newLeaseDeadline) {
		this.localLeaseDeadline = Objects.requireNonNull(newLeaseDeadline, "newLeaseDeadline must not be null");
	}

	/**
	 * Fallback check used when PostgreSQL is transiently unreachable during heartbeats.
	 */
	public boolean isLocallyExpired(Instant now) {
		Objects.requireNonNull(now, "now must not be null");
		return !now.isBefore(localLeaseDeadline);
	}

	/**
	 * Atomically marks this execution as zombie-terminated.
	 *
	 * @return {@code true} if this call transitioned the flag from {@code false} to {@code true}
	 */
	public boolean markZombieTerminated() {
		return zombieTerminated.compareAndSet(false, true);
	}

	public boolean isZombieTerminated() {
		return zombieTerminated.get();
	}
}
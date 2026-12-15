package com.zapflow.internal.registry;

import com.zapflow.api.exception.InvalidWorkflowDefinitionException;
import com.zapflow.api.exception.WorkflowNotFoundException;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * In-memory lookup index of all validated workflow definitions and steps registered on this JVM.
 * Populated once at startup by {@link WorkflowBeanScanner} and then frozen.
 */
public class WorkflowRegistry {

	private final Map<String, RegisteredWorkflow> workflowsByName = new ConcurrentHashMap<>();
	private final Map<StepKey, RegisteredStep> stepsByKey = new ConcurrentHashMap<>();
	private final AtomicBoolean frozen = new AtomicBoolean(false);
	private volatile Set<String> registeredWorkflowNames = Set.of();

	/**
	 * Registers a validated workflow definition. Enforces v1's one-active-version-per-name rule.
	 */
	public synchronized void register(RegisteredWorkflow workflow) {
		Objects.requireNonNull(workflow, "workflow must not be null");
		if (frozen.get()) {
			throw new IllegalStateException("WorkflowRegistry is frozen and cannot accept new registrations");
		}

		RegisteredWorkflow existing = workflowsByName.putIfAbsent(workflow.workflowName(), workflow);
		if (existing != null) {
			throw new InvalidWorkflowDefinitionException(
					"Duplicate @WorkflowDefinition name '" + workflow.workflowName()
							+ "' detected; ZapFlow v1 supports one active definition per workflow name"
			);
		}

		for (RegisteredStep step : workflow.orderedSteps()) {
			stepsByKey.put(step.key(), step);
		}

		registeredWorkflowNames = Set.copyOf(workflowsByName.keySet());
	}

	/**
	 * Prevents further modifications after startup scanning completes.
	 */
	public void freeze() {
		frozen.set(true);
	}

	public boolean isFrozen() {
		return frozen.get();
	}

	public Optional<RegisteredWorkflow> findWorkflow(String workflowName) {
		if (workflowName == null || workflowName.isBlank()) {
			return Optional.empty();
		}
		return Optional.ofNullable(workflowsByName.get(workflowName));
	}

	public RegisteredWorkflow getRequiredWorkflow(String workflowName) {
		return findWorkflow(workflowName)
				.orElseThrow(() -> WorkflowNotFoundException.forName(workflowName));
	}

	public Optional<RegisteredStep> findStep(StepKey stepKey) {
		Objects.requireNonNull(stepKey, "stepKey must not be null");
		return Optional.ofNullable(stepsByKey.get(stepKey));
	}

	public Optional<RegisteredStep> findStep(String workflowName, String stepName) {
		if (workflowName == null || workflowName.isBlank() || stepName == null || stepName.isBlank()) {
			return Optional.empty();
		}
		return Optional.ofNullable(stepsByKey.get(new StepKey(workflowName, stepName)));
	}

	public RegisteredStep getRequiredStep(StepKey stepKey) {
		return findStep(stepKey)
				.orElseThrow(() -> WorkflowNotFoundException.forStep(
						stepKey.workflowName(),
						stepKey.stepName()
				));
	}

	/**
	 * Unmodifiable snapshot of registered workflow names for capability-filtered SQL polling.
	 */
	public Set<String> getRegisteredWorkflowNames() {
		return registeredWorkflowNames;
	}

	public boolean containsWorkflow(String workflowName) {
		return findWorkflow(workflowName).isPresent();
	}

	public int workflowCount() {
		return workflowsByName.size();
	}
}
package com.zapflow.internal.registry;

/**
 * Composite routing key mapping a persisted {@code workflow_instances} row
 * ({@code workflow_name}, {@code current_step}) to its {@link RegisteredStep}.
 */
public record StepKey(String workflowName, String stepName) {

	public StepKey {
		if (workflowName == null || workflowName.isBlank()) {
			throw new IllegalArgumentException("workflowName must not be null or blank");
		}
		if (stepName == null || stepName.isBlank()) {
			throw new IllegalArgumentException("stepName must not be null or blank");
		}
	}
}
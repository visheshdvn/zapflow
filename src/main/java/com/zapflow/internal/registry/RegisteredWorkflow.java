package com.zapflow.internal.registry;

import java.util.List;
import java.util.Objects;

/**
 * Immutable metadata for a validated {@code @WorkflowDefinition} bean.
 */
public record RegisteredWorkflow(
		String workflowName,
		String workflowVersion,
		String entryStepName,
		List<RegisteredStep> orderedSteps
)
{
	public RegisteredWorkflow
	{
		if(workflowName == null || workflowName.isBlank()) {
			throw new IllegalArgumentException("workflowName must not be null or blank");
		}
		if(workflowVersion == null || workflowVersion.isBlank()) {
			throw new IllegalArgumentException("workflowVersion must not be null or blank");
		}
		if(entryStepName == null || entryStepName.isBlank()) {
			throw new IllegalArgumentException("entryStepName must not be null or blank");
		}
		Objects.requireNonNull(orderedSteps, "orderedSteps must not be null");
		if(orderedSteps.isEmpty()) {
			throw new IllegalArgumentException("orderedSteps must not be empty");
		}
		orderedSteps = List.copyOf(orderedSteps);
	}
}
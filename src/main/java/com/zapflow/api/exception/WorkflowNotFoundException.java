package com.zapflow.api.exception;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Thrown when a requested workflow instance ID, workflow definition name,
 * or workflow step does not exist.
 */
public class WorkflowNotFoundException extends ZapflowException
{

	private final UUID workflowId;
	private final String workflowName;
	private final String stepName;

	private WorkflowNotFoundException(String message, UUID workflowId, String workflowName, String stepName)
	{
		super(message);
		this.workflowId = workflowId;
		this.workflowName = workflowName;
		this.stepName = stepName;
	}

	public static WorkflowNotFoundException forId(UUID workflowId)
	{
		Objects.requireNonNull(workflowId, "workflowId must not be null");
		return new WorkflowNotFoundException("Workflow instance not found: " + workflowId, workflowId, null, null);
	}

	public static WorkflowNotFoundException forName(String workflowName)
	{
		if(workflowName == null || workflowName.isBlank()) {
			throw new IllegalArgumentException("workflowName must not be null or blank");
		}
		return new WorkflowNotFoundException(
				"No registered workflow definition found with name: '" + workflowName + "'",
											 null,
											 workflowName,
											 null
		);
	}

	public static WorkflowNotFoundException forStep(String workflowName, String stepName)
	{
		if(workflowName == null || workflowName.isBlank()) {
			throw new IllegalArgumentException("workflowName must not be null or blank");
		}
		if(stepName == null || stepName.isBlank()) {
			throw new IllegalArgumentException("stepName must not be null or blank");
		}
		return new WorkflowNotFoundException(
				"No registered step '" + stepName + "' for workflow '" + workflowName + "'",
				null,
				workflowName,
				stepName
		);
	}

	public Optional<UUID> getWorkflowId()
	{
		return Optional.ofNullable(workflowId);
	}

	public Optional<String> getWorkflowName()
	{
		return Optional.ofNullable(workflowName);
	}

	public Optional<String> getStepName()
	{
		return Optional.ofNullable(stepName);
	}
}
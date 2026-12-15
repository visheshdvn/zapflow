package com.zapflow.api.exception;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Thrown when a requested workflow definition name or persisted workflow instance ID does not exist.
 */
public class WorkflowNotFoundException extends ZapflowException
{

	private final UUID workflowId;
	private final String workflowName;

	private WorkflowNotFoundException(String message, UUID workflowId, String workflowName)
	{
		super(message);
		this.workflowId = workflowId;
		this.workflowName = workflowName;
	}

	public static WorkflowNotFoundException forId(UUID workflowId)
	{
		Objects.requireNonNull(workflowId, "workflowId must not be null");
		return new WorkflowNotFoundException("Workflow instance not found: " + workflowId, workflowId, null);
	}

	public static WorkflowNotFoundException forName(String workflowName)
	{
		if(workflowName == null || workflowName.isBlank()) {
			throw new IllegalArgumentException("workflowName must not be null or blank");
		}
		return new WorkflowNotFoundException(
				"No registered workflow definition found with name: '" + workflowName + "'",
											 null,
											 workflowName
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
}
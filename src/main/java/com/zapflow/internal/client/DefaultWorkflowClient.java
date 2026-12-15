package com.zapflow.internal.client;

import com.zapflow.api.WorkflowClient;
import com.zapflow.api.WorkflowInstance;
import com.zapflow.internal.execution.JsonPayloadCodec;
import com.zapflow.internal.interfaces.WorkflowClientRepository;
import com.zapflow.internal.persistence.WorkflowInstanceRecord;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Default {@link WorkflowClient} implementation that validates workflow start requests,
 * serializes initial {@code shared_context}, and enqueues instances via {@link WorkflowClientRepository}.
 */
public class DefaultWorkflowClient implements WorkflowClient
{
	// TODO: Resolve workflowVersion and entryStep from WorkflowRegistry and validate workflow registration.
	private static final String DEFAULT_WORKFLOW_VERSION = "0.0.1";
	private static final String DEFAULT_ENTRY_STEP = "FIRST_STEP";

	private final JsonPayloadCodec jsonPayloadCodec;
	private final WorkflowClientRepository workflowClientRepository;

	public DefaultWorkflowClient(
			JsonPayloadCodec jsonPayloadCodec,
			WorkflowClientRepository workflowClientRepository
	)
	{
		this.jsonPayloadCodec = Objects.requireNonNull(jsonPayloadCodec, "jsonPayloadCodec must not be null");
		this.workflowClientRepository = Objects.requireNonNull(
				workflowClientRepository, "workflowClientRepository must not be null"
		);
	}

	@Override
	public UUID startWorkflow(String workflowName, Map<String, ?> initialContext)
	{
		String sharedContextJson = prepareAndSerialize(workflowName, initialContext);

		return workflowClientRepository.insert(
				workflowName,
				DEFAULT_WORKFLOW_VERSION,
				DEFAULT_ENTRY_STEP,
				sharedContextJson
		);
	}

	@Override
	public UUID startWorkflow(String workflowName, Map<String, ?> initialContext, Instant scheduledAt)
	{
		String sharedContextJson = prepareAndSerialize(workflowName, initialContext);

		return workflowClientRepository.insert(
				workflowName,
				DEFAULT_WORKFLOW_VERSION,
				DEFAULT_ENTRY_STEP,
				sharedContextJson,
				scheduledAt
		);
	}

	private String prepareAndSerialize(String workflowName, Map<String, ?> initialContext)
	{
		if (workflowName == null || workflowName.isBlank()) {
			throw new IllegalArgumentException("workflowName must not be null or blank");
		}
		return jsonPayloadCodec.serializeInitialContext(initialContext);
	}

	@Override
	public Optional<WorkflowInstance> findById(UUID workflowId)
	{
		requireNonNullWorkflowId(workflowId);
		return workflowClientRepository.findById(workflowId)
									   .map(WorkflowInstanceRecord::toWorkflowInstance);
	}

	@Override
	public boolean cancelWorkflow(UUID workflowId)
	{
		requireNonNullWorkflowId(workflowId);
		return workflowClientRepository.cancel(workflowId);
	}

	private static void requireNonNullWorkflowId(UUID workflowId)
	{
		if (workflowId == null) {
			throw new IllegalArgumentException("workflowId must not be null");
		}
	}
}

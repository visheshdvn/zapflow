package com.zapflow.api;

import com.zapflow.api.exception.PayloadSerializationException;
import com.zapflow.api.exception.WorkflowNotFoundException;

import java.util.Map;
import java.util.UUID;

/**
 * Public entry point for triggering and managing durable ZapFlow workflows.
 *
 * <p>Operations participate in the caller's active Spring {@code @Transactional} boundary
 * so business writes and workflow creation commit atomically (Transactional Outbox).</p>
 */
public interface WorkflowClient {

    // TODO: add check if the workflowName is registered in the system, if not throw WorkflowNotFoundException
    /**
     * Creates and enqueues a new workflow instance in {@code PENDING} state.
     *
     * <p>All entries in {@code initialContext} are persisted into the workflow's
     * {@code shared_context} JSONB state and are immediately accessible from the
     * entry step (and all downstream steps) via {@link WorkflowContext}.</p>
     *
     * @param workflowName   the unique name declared on {@code @WorkflowDefinition}
     * @param initialContext optional initial key-value pairs to seed {@link WorkflowContext}
     *                       (may be {@code null} or empty; keys must not be {@code null} or blank)
     * @return the unique ID of the newly created workflow instance
     * @throws IllegalArgumentException      if {@code workflowName} is {@code null}/blank
     *                                       or {@code initialContext} contains a {@code null}/blank key
    //  * @throws WorkflowNotFoundException     if no workflow with {@code workflowName} is registered
     * @throws PayloadSerializationException if any value in {@code initialContext} cannot be serialized to JSON
     */
    UUID startWorkflow(String workflowName, Map<String, ?> initialContext);
}
package com.zapflow.api;

/**
 * Lifecycle states of a durable workflow instance in {@code workflow_instances}.
 */
public enum WorkflowStatus {
    PENDING,
    RUNNING,
    COMPLETED,
    FAILED,
    DEAD_LETTER,
    CANCELLED
}

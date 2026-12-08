package com.zapflow.api;

/**
 * Lifecycle states of a durable workflow instance in {@code workflow_instances}.
 */
public enum WorkflowStatus {
    PENDING,
    RUNNING,
    WAITING_ON_HUMAN,
    COMPLETED,
    FAILED,
    DEAD_LETTER,
    CANCELLED
}

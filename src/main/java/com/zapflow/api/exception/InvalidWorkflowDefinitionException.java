package com.zapflow.api.exception;

import java.util.Objects;
import java.util.Optional;

/**
 * Thrown at startup when a {@code @WorkflowDefinition} bean violates structural,
 * ordering, retry-policy, or method-signature validation rules.
 */
public class InvalidWorkflowDefinitionException extends ZapflowException {

	private final Class<?> workflowClass;

	public InvalidWorkflowDefinitionException(String message) {
		super(requireNonBlank(message, "message"));
		this.workflowClass = null;
	}

	public InvalidWorkflowDefinitionException(String message, Throwable cause) {
		super(requireNonBlank(message, "message"), cause);
		this.workflowClass = null;
	}

	public InvalidWorkflowDefinitionException(Class<?> workflowClass, String reason) {
		this(workflowClass, reason, null);
	}

	public InvalidWorkflowDefinitionException(Class<?> workflowClass, String reason, Throwable cause) {
		super(formatMessage(workflowClass, reason), cause);
		this.workflowClass = Objects.requireNonNull(workflowClass, "workflowClass must not be null");
	}

	public Optional<Class<?>> getWorkflowClass() {
		return Optional.ofNullable(workflowClass);
	}

	private static String formatMessage(Class<?> workflowClass, String reason) {
		Objects.requireNonNull(workflowClass, "workflowClass must not be null");
		String validReason = requireNonBlank(reason, "reason");
		return "Invalid workflow definition on " + workflowClass.getName() + ": " + validReason;
	}

	private static String requireNonBlank(String value, String fieldName) {
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException(fieldName + " must not be null or blank");
		}
		return value;
	}
}
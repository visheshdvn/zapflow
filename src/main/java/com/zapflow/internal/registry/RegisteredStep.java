package com.zapflow.internal.registry;

import java.lang.reflect.Method;
import java.util.Objects;

/**
 * Immutable execution metadata for a validated {@code @WorkflowStep} method.
 */
public record RegisteredStep(
		StepKey key,
		int order,
		Object beanProxy,
		Method invocableMethod,
		ParameterBinding parameterBinding,
		Class<?> returnType,
		StepRetryPolicy retryPolicy,
		boolean alwaysExecute,
		String nextStepName,
		String nextAlwaysExecuteStepName
)
{

	public RegisteredStep
	{
		Objects.requireNonNull(key, "key must not be null");
		if(order <= 0) {
			throw new IllegalArgumentException("order must be positive, got: " + order);
		}
		Objects.requireNonNull(beanProxy, "beanProxy must not be null");
		Objects.requireNonNull(invocableMethod, "invocableMethod must not be null");
		Objects.requireNonNull(parameterBinding, "parameterBinding must not be null");
		Objects.requireNonNull(returnType, "returnType must not be null");
		Objects.requireNonNull(retryPolicy, "retryPolicy must not be null");
	}

	public String workflowName()
	{
		return key.workflowName();
	}

	public String stepName()
	{
		return key.stepName();
	}

	public boolean hasReturnValue()
	{
		return returnType != void.class && returnType != Void.class;
	}

	public boolean isTerminal()
	{
		return nextStepName == null;
	}

	public boolean hasNextAlwaysExecuteStep()
	{
		return nextAlwaysExecuteStepName != null;
	}

	/**
	 * Pre-resolved parameter positions for a step method so {@code StepArgumentResolver}
	 * can construct invocation arguments in O(1) time.
	 */
	public record ParameterBinding(
			int parameterCount, int contextParameterIndex, int payloadParameterIndex, Class<?> payloadType
	)
	{
		public static final int ABSENT = -1;

		public ParameterBinding
		{
			if(parameterCount < 0 || parameterCount > 2) {
				throw new IllegalArgumentException("parameterCount must be between 0 and 2");
			}
			if(payloadParameterIndex != ABSENT && payloadType == null) {
				throw new IllegalArgumentException("payloadType is required when payloadParameterIndex is set");
			}
		}

		public boolean hasContextParameter()
		{
			return contextParameterIndex != ABSENT;
		}

		public boolean hasPayloadParameter()
		{
			return payloadParameterIndex != ABSENT;
		}
	}
}
package com.zapflow.internal.registry;

import com.zapflow.api.annotation.WorkflowStep;

import java.util.Objects;

/**
 * Immutable per-step retry policy parsed from {@link WorkflowStep}.
 */
public record StepRetryPolicy(
		int maxAttempts, long retryDelaySeconds, double backoffMultiplier
)
{
	public StepRetryPolicy
	{
		if(maxAttempts < 1) {
			throw new IllegalArgumentException("maxAttempts must be >= 1, got: " + maxAttempts);
		}
		if(retryDelaySeconds < 0) {
			throw new IllegalArgumentException("retryDelaySeconds must be >= 0, got: " + retryDelaySeconds);
		}
		if(!Double.isFinite(backoffMultiplier) || backoffMultiplier < 1.0) {
			throw new IllegalArgumentException("backoffMultiplier must be finite and >= 1.0, got: " + backoffMultiplier);
		}
	}

	public static StepRetryPolicy from(WorkflowStep annotation)
	{
		Objects.requireNonNull(annotation, "annotation must not be null");
		return new StepRetryPolicy(
				annotation.maxAttempts(),
								   annotation.retryDelaySeconds(),
								   annotation.backoffMultiplier()
		);
	}
}
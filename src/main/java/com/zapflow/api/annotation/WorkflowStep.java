package com.zapflow.api.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares a durable step method inside a {@link WorkflowDefinition} class, along with its
 * execution order, step identifier, retry policy, and compensation behavior.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface WorkflowStep {

    /**
     * Required execution order within the workflow. Validated at startup as positive and
     * unique per workflow.
     *
     * @return the 1-based execution order of this step
     */
    int order();

    /**
     * Optional step identifier persisted to {@code workflow_instances.current_step}.
     * When blank, the Java method name is used as the step identifier.
     *
     * @return the logical step name, or an empty string to default to the method name
     */
    String name() default "";

    /**
     * Maximum total execution attempts including the initial run (must be {@code >= 1}).
     *
     * @return the maximum number of attempts for this step
     */
    int maxAttempts() default 3;

    /**
     * Base delay in seconds before retrying a failed attempt (must be {@code >= 0}).
     *
     * @return the base retry delay in seconds
     */
    long retryDelaySeconds() default 5L;

    /**
     * Exponential backoff multiplier applied across retry attempts (must be {@code >= 1.0}).
     *
     * @return the retry backoff multiplier
     */
    double backoffMultiplier() default 2.0;

    /**
     * When {@code true}, marks this step as a cleanup/compensation step that executes even if
     * an earlier step exhausted its retries.
     *
     * @return {@code true} if this step should always execute on failure recovery
     */
    boolean alwaysExecute() default false;
}

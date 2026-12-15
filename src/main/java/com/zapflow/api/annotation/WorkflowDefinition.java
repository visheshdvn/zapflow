package com.zapflow.api.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.core.annotation.AliasFor;
import org.springframework.stereotype.Component;

/**
 * Marks a class as a durable ZapFlow workflow definition and registers it as a Spring bean.
 *
 * <p>Classes annotated with {@code @WorkflowDefinition} are automatically discovered by Spring's
 * component scan via the {@link Component} meta-annotation without requiring an extra
 * {@code @Service} or {@code @Component}. Workflow names remain independent of Spring bean names.</p>
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Component
public @interface WorkflowDefinition {

    /**
     * Shorthand alias for {@link #name()}, allowing concise declarations such as
     * {@code @WorkflowDefinition("order-flow")}.
     *
     * @return the unique logical workflow name
     */
    @AliasFor("name")
    String value() default "";

    /**
     * Unique logical workflow name persisted to {@code workflow_instances.workflow_name}.
     * Validated as non-blank at startup.
     *
     * @return the unique logical workflow name
     */
    @AliasFor("value")
    String name() default "";

    /**
     * Semantic or string version persisted to {@code workflow_instances.workflow_version}
     * ({@code VARCHAR(64)}). Stored as execution metadata; in v1, one active version per
     * {@code workflowName} is supported.
     *
     * @return the workflow version string
     */
    String version() default "1.0.0";
}

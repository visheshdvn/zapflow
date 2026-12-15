package com.zapflow.api.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.Method;

import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.stereotype.Component;

import static org.assertj.core.api.Assertions.assertThat;

class WorkflowAnnotationsTest {

    @Test
    void workflowDefinitionHasExpectedMetaAnnotations() {
        Retention retention = WorkflowDefinition.class.getAnnotation(Retention.class);
        Target target = WorkflowDefinition.class.getAnnotation(Target.class);
        Documented documented = WorkflowDefinition.class.getAnnotation(Documented.class);
        Component component = WorkflowDefinition.class.getAnnotation(Component.class);

        assertThat(retention).isNotNull();
        assertThat(retention.value()).isEqualTo(RetentionPolicy.RUNTIME);
        assertThat(target).isNotNull();
        assertThat(target.value()).containsExactly(ElementType.TYPE);
        assertThat(documented).isNotNull();
        assertThat(component).isNotNull();
        assertThat(component.value()).isEmpty();
    }

    @Test
    void workflowStepHasExpectedMetaAnnotations() {
        Retention retention = WorkflowStep.class.getAnnotation(Retention.class);
        Target target = WorkflowStep.class.getAnnotation(Target.class);
        Documented documented = WorkflowStep.class.getAnnotation(Documented.class);

        assertThat(retention).isNotNull();
        assertThat(retention.value()).isEqualTo(RetentionPolicy.RUNTIME);
        assertThat(target).isNotNull();
        assertThat(target.value()).containsExactly(ElementType.METHOD);
        assertThat(documented).isNotNull();
    }

    @Test
    void workflowDefinitionResolvesValueShorthandAndDefaultVersion() {
        WorkflowDefinition definition = AnnotatedElementUtils.findMergedAnnotation(
                ShorthandWorkflow.class, WorkflowDefinition.class);

        assertThat(definition).isNotNull();
        assertThat(definition.value()).isEqualTo("my-flow");
        assertThat(definition.name()).isEqualTo("my-flow");
        assertThat(definition.version()).isEqualTo("1.0.0");

        Component component = AnnotatedElementUtils.findMergedAnnotation(
                ShorthandWorkflow.class, Component.class);
        assertThat(component).isNotNull();
        assertThat(component.value()).isEmpty();
    }

    @Test
    void workflowDefinitionResolvesExplicitNameAndCustomVersion() {
        WorkflowDefinition definition = AnnotatedElementUtils.findMergedAnnotation(
                ExplicitWorkflow.class, WorkflowDefinition.class);

        assertThat(definition).isNotNull();
        assertThat(definition.value()).isEqualTo("my-flow");
        assertThat(definition.name()).isEqualTo("my-flow");
        assertThat(definition.version()).isEqualTo("2.1.0");
    }

    @Test
    void workflowStepExposesExpectedDefaultsAndCustomOverrides() throws NoSuchMethodException {
        Method defaultMethod = SampleSteps.class.getDeclaredMethod("defaultStep");
        WorkflowStep defaultStep = AnnotationUtils.findAnnotation(defaultMethod, WorkflowStep.class);

        assertThat(defaultStep).isNotNull();
        assertThat(defaultStep.order()).isEqualTo(1);
        assertThat(defaultStep.name()).isEmpty();
        assertThat(defaultStep.maxAttempts()).isEqualTo(3);
        assertThat(defaultStep.retryDelaySeconds()).isEqualTo(5L);
        assertThat(defaultStep.backoffMultiplier()).isEqualTo(2.0);
        assertThat(defaultStep.alwaysExecute()).isFalse();

        Method customMethod = SampleSteps.class.getDeclaredMethod("customStep");
        WorkflowStep customStep = AnnotationUtils.findAnnotation(customMethod, WorkflowStep.class);

        assertThat(customStep).isNotNull();
        assertThat(customStep.order()).isEqualTo(2);
        assertThat(customStep.name()).isEqualTo("charge-card");
        assertThat(customStep.maxAttempts()).isEqualTo(5);
        assertThat(customStep.retryDelaySeconds()).isEqualTo(10L);
        assertThat(customStep.backoffMultiplier()).isEqualTo(1.5);
        assertThat(customStep.alwaysExecute()).isTrue();
    }

    @WorkflowDefinition("my-flow")
    private static class ShorthandWorkflow {
    }

    @WorkflowDefinition(name = "my-flow", version = "2.1.0")
    private static class ExplicitWorkflow {
    }

    private static class SampleSteps {

        @WorkflowStep(order = 1)
        void defaultStep() {
        }

        @WorkflowStep(
                order = 2,
                name = "charge-card",
                maxAttempts = 5,
                retryDelaySeconds = 10L,
                backoffMultiplier = 1.5,
                alwaysExecute = true
        )
        void customStep() {
        }
    }
}

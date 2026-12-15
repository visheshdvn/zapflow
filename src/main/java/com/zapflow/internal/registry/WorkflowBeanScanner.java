package com.zapflow.internal.registry;

import com.zapflow.api.annotation.WorkflowDefinition;
import com.zapflow.api.annotation.WorkflowStep;
import com.zapflow.api.exception.InvalidWorkflowDefinitionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.MethodIntrospector;
import org.springframework.core.annotation.AnnotatedElementUtils;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.Objects;

/**
 * Discovers all Spring beans annotated with {@link WorkflowDefinition} once all singletons
 * are initialized, validates them via {@link WorkflowDefinitionValidator}, and freezes
 * {@link WorkflowRegistry}.
 */
public class WorkflowBeanScanner implements SmartInitializingSingleton {

	private static final Logger log = LoggerFactory.getLogger(WorkflowBeanScanner.class);

	private final ListableBeanFactory beanFactory;
	private final WorkflowDefinitionValidator validator;
	private final WorkflowRegistry registry;

	public WorkflowBeanScanner(
			ListableBeanFactory beanFactory,
			WorkflowDefinitionValidator validator,
			WorkflowRegistry registry
	) {
		this.beanFactory = Objects.requireNonNull(beanFactory, "beanFactory must not be null");
		this.validator = Objects.requireNonNull(validator, "validator must not be null");
		this.registry = Objects.requireNonNull(registry, "registry must not be null");
	}

	@Override
	public void afterSingletonsInstantiated() {
		Map<String, Object> workflowBeans = beanFactory.getBeansWithAnnotation(WorkflowDefinition.class);

		for (Map.Entry<String, Object> entry : workflowBeans.entrySet()) {
			String beanName = entry.getKey();
			Object beanProxy = entry.getValue();
			Class<?> targetClass = AopUtils.getTargetClass(beanProxy);

			WorkflowDefinition definition = AnnotatedElementUtils.findMergedAnnotation(
					targetClass,
					WorkflowDefinition.class
			);
			if (definition == null) {
				throw new InvalidWorkflowDefinitionException(
						targetClass,
						"bean '" + beanName + "' matched @WorkflowDefinition scan but annotation could not be resolved"
				);
			}

			Map<Method, WorkflowStep> stepMethods = MethodIntrospector.selectMethods(
					targetClass,
					(MethodIntrospector.MetadataLookup<WorkflowStep>) method -> AnnotatedElementUtils.findMergedAnnotation(
							method,
							WorkflowStep.class
					)
			);

			RegisteredWorkflow workflow = validator.validateAndBuild(
					targetClass,
					beanProxy,
					definition,
					stepMethods
			);

			registry.register(workflow);

			log.info(
					"Registered ZapFlow workflow '{}' (version={}, steps={}, entryStep='{}')",
					workflow.workflowName(),
					workflow.workflowVersion(),
					workflow.orderedSteps().size(),
					workflow.entryStepName()
			);
		}

		registry.freeze();
		log.debug("ZapFlow WorkflowRegistry frozen with {} workflow(s)", registry.workflowCount());
	}
}
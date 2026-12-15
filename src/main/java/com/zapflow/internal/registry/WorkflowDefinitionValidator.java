package com.zapflow.internal.registry;

import com.zapflow.api.WorkflowContext;
import com.zapflow.api.annotation.WorkflowDefinition;
import com.zapflow.api.annotation.WorkflowStep;
import com.zapflow.api.exception.InvalidWorkflowDefinitionException;
import org.springframework.aop.support.AopUtils;
import org.springframework.util.ClassUtils;
import org.springframework.util.ReflectionUtils;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Boot-time validator that verifies {@link WorkflowDefinition} beans and compiles
 * their {@link WorkflowStep} methods into a linked {@link RegisteredWorkflow}.
 */
public class WorkflowDefinitionValidator {

	private static final int MAX_WORKFLOW_NAME_LENGTH = 255;
	private static final int MAX_WORKFLOW_VERSION_LENGTH = 64;
	private static final int MAX_STEP_NAME_LENGTH = 255;

	public RegisteredWorkflow validateAndBuild(
			Class<?> targetClass,
			Object beanProxy,
			WorkflowDefinition definition,
			Map<Method, WorkflowStep> annotatedMethods
	) {
		Objects.requireNonNull(targetClass, "targetClass must not be null");
		Objects.requireNonNull(beanProxy, "beanProxy must not be null");
		Objects.requireNonNull(definition, "definition must not be null");
		Objects.requireNonNull(annotatedMethods, "annotatedMethods must not be null");

		String workflowName = resolveAndValidateWorkflowName(targetClass, definition);
		String workflowVersion = resolveAndValidateVersion(targetClass, definition);

		if (annotatedMethods.isEmpty()) {
			throw new InvalidWorkflowDefinitionException(
					targetClass,
					"must declare at least one @WorkflowStep method"
			);
		}

		List<StepDraft> drafts = new ArrayList<>(annotatedMethods.size());
		Set<Integer> seenOrders = new HashSet<>();
		Set<String> seenStepNames = new HashSet<>();

		for (Map.Entry<Method, WorkflowStep> entry : annotatedMethods.entrySet()) {
			Method targetMethod = entry.getKey();
			WorkflowStep stepAnnotation = entry.getValue();

			StepDraft draft = validateStepMethod(
					targetClass,
					beanProxy,
					targetMethod,
					stepAnnotation,
					seenOrders,
					seenStepNames
			);
			drafts.add(draft);
		}

		drafts.sort(Comparator.comparingInt(StepDraft::order));
		validateStepTransitions(targetClass, drafts);

		List<RegisteredStep> linkedSteps = linkSteps(workflowName, beanProxy, drafts);
		String entryStepName = linkedSteps.getFirst().stepName();

		return new RegisteredWorkflow(workflowName, workflowVersion, entryStepName, linkedSteps);
	}

	private String resolveAndValidateWorkflowName(Class<?> targetClass, WorkflowDefinition definition) {
		String rawName = !definition.name().isBlank() ? definition.name() : definition.value();
		if (rawName == null || rawName.isBlank()) {
			throw new InvalidWorkflowDefinitionException(
					targetClass,
					"@WorkflowDefinition name/value must not be blank"
			);
		}
		String name = rawName.trim();
		if (name.length() > MAX_WORKFLOW_NAME_LENGTH) {
			throw new InvalidWorkflowDefinitionException(
					targetClass,
					"workflowName exceeds max length of " + MAX_WORKFLOW_NAME_LENGTH + " characters"
			);
		}
		return name;
	}

	private String resolveAndValidateVersion(Class<?> targetClass, WorkflowDefinition definition) {
		String rawVersion = definition.version();
		if (rawVersion == null || rawVersion.isBlank()) {
			throw new InvalidWorkflowDefinitionException(
					targetClass,
					"@WorkflowDefinition version must not be blank"
			);
		}
		String version = rawVersion.trim();
		if (version.length() > MAX_WORKFLOW_VERSION_LENGTH) {
			throw new InvalidWorkflowDefinitionException(
					targetClass,
					"workflowVersion exceeds max length of " + MAX_WORKFLOW_VERSION_LENGTH + " characters"
			);
		}
		return version;
	}

	private StepDraft validateStepMethod(
			Class<?> targetClass,
			Object beanProxy,
			Method targetMethod,
			WorkflowStep stepAnnotation,
			Set<Integer> seenOrders,
			Set<String> seenStepNames
	) {
		int modifiers = targetMethod.getModifiers();
		if (!Modifier.isPublic(modifiers)) {
			throw new InvalidWorkflowDefinitionException(
					targetClass,
					"@WorkflowStep method '" + targetMethod.getName() + "' must be public"
			);
		}
		if (Modifier.isStatic(modifiers)) {
			throw new InvalidWorkflowDefinitionException(
					targetClass,
					"@WorkflowStep method '" + targetMethod.getName() + "' must not be static"
			);
		}

		int order = stepAnnotation.order();
		if (order <= 0) {
			throw new InvalidWorkflowDefinitionException(
					targetClass,
					"@WorkflowStep method '" + targetMethod.getName() + "' must have a positive order, got: " + order
			);
		}
		if (!seenOrders.add(order)) {
			throw new InvalidWorkflowDefinitionException(
					targetClass,
					"duplicate @WorkflowStep order: " + order
			);
		}

		String stepName = !stepAnnotation.name().isBlank()
				? stepAnnotation.name().trim()
				: targetMethod.getName();
		if (stepName.length() > MAX_STEP_NAME_LENGTH) {
			throw new InvalidWorkflowDefinitionException(
					targetClass,
					"step name '" + stepName + "' exceeds max length of " + MAX_STEP_NAME_LENGTH + " characters"
			);
		}
		if (!seenStepNames.add(stepName)) {
			throw new InvalidWorkflowDefinitionException(
					targetClass,
					"duplicate @WorkflowStep name: '" + stepName + "'"
			);
		}

		StepRetryPolicy retryPolicy;
		try {
			retryPolicy = StepRetryPolicy.from(stepAnnotation);
		} catch (IllegalArgumentException ex) {
			throw new InvalidWorkflowDefinitionException(
					targetClass,
					"invalid retry policy on step '" + stepName + "': " + ex.getMessage()
			);
		}

		Method invocableMethod = resolveInvocableMethod(targetClass, beanProxy, targetMethod, stepName);
		RegisteredStep.ParameterBinding binding = resolveParameterBinding(targetClass, targetMethod, stepName);

		return new StepDraft(
				stepName,
				order,
				invocableMethod,
				binding,
				targetMethod.getReturnType(),
				retryPolicy,
				stepAnnotation.alwaysExecute()
		);
	}

	private Method resolveInvocableMethod(
			Class<?> targetClass,
			Object beanProxy,
			Method targetMethod,
			String stepName
	) {
		try {
			Method invocable = AopUtils.selectInvocableMethod(targetMethod, beanProxy.getClass());
			ReflectionUtils.makeAccessible(invocable);
			return invocable;
		} catch (IllegalStateException ex) {
			throw new InvalidWorkflowDefinitionException(
					targetClass,
					"step '" + stepName + "' is not invocable through Spring proxy "
							+ beanProxy.getClass().getName()
							+ " (if using JDK dynamic proxies, declare the step method on the proxied interface)"
			);
		}
	}

	private RegisteredStep.ParameterBinding resolveParameterBinding(
			Class<?> targetClass,
			Method method,
			String stepName
	) {
		Class<?>[] paramTypes = method.getParameterTypes();
		if (paramTypes.length > 2) {
			throw new InvalidWorkflowDefinitionException(
					targetClass,
					"step '" + stepName + "' accepts at most 2 parameters (optional payload and/or WorkflowContext), found: "
							+ paramTypes.length
			);
		}

		int contextIdx = RegisteredStep.ParameterBinding.ABSENT;
		int payloadIdx = RegisteredStep.ParameterBinding.ABSENT;
		Class<?> payloadType = null;

		for (int i = 0; i < paramTypes.length; i++) {
			Class<?> paramType = paramTypes[i];
			if (WorkflowContext.class.equals(paramType)) {
				if (contextIdx != RegisteredStep.ParameterBinding.ABSENT) {
					throw new InvalidWorkflowDefinitionException(
							targetClass,
							"step '" + stepName + "' declares duplicate WorkflowContext parameters"
					);
				}
				contextIdx = i;
			} else if (WorkflowContext.class.isAssignableFrom(paramType)) {
				throw new InvalidWorkflowDefinitionException(
						targetClass,
						"step '" + stepName + "' must declare parameter type WorkflowContext, not subtype "
								+ paramType.getName()
				);
			} else {
				if (payloadIdx != RegisteredStep.ParameterBinding.ABSENT) {
					throw new InvalidWorkflowDefinitionException(
							targetClass,
							"step '" + stepName + "' declares multiple payload parameters; at most one payload parameter is supported"
					);
				}
				if (paramType.isPrimitive()) {
					throw new InvalidWorkflowDefinitionException(
							targetClass,
							"step '" + stepName + "' payload parameter cannot be primitive type '"
									+ paramType.getName() + "'; use the boxed wrapper or a DTO"
					);
				}
				payloadIdx = i;
				payloadType = paramType;
			}
		}

		return new RegisteredStep.ParameterBinding(paramTypes.length, contextIdx, payloadIdx, payloadType);
	}

	private void validateStepTransitions(Class<?> targetClass, List<StepDraft> sortedDrafts) {
		for (int i = 0; i < sortedDrafts.size(); i++) {
			StepDraft current = sortedDrafts.get(i);
			RegisteredStep.ParameterBinding binding = current.parameterBinding();

			if (!binding.hasPayloadParameter()) {
				continue;
			}

			if (current.alwaysExecute()) {
				throw new InvalidWorkflowDefinitionException(
						targetClass,
						"alwaysExecute step '" + current.stepName()
								+ "' cannot declare a payload parameter because prior steps may have failed; read state via WorkflowContext instead"
				);
			}

			if (i == 0) {
				throw new InvalidWorkflowDefinitionException(
						targetClass,
						"entry step '" + current.stepName()
								+ "' cannot declare a payload parameter; read initial workflow inputs from WorkflowContext"
				);
			}

			StepDraft previous = sortedDrafts.get(i - 1);
			Class<?> prevReturnType = previous.returnType();
			if (prevReturnType == void.class || prevReturnType == Void.class) {
				throw new InvalidWorkflowDefinitionException(
						targetClass,
						"step '" + current.stepName() + "' expects payload of type "
								+ binding.payloadType().getName()
								+ ", but previous step '" + previous.stepName() + "' returns void"
				);
			}

			if (!ClassUtils.isAssignable(binding.payloadType(), prevReturnType)) {
				throw new InvalidWorkflowDefinitionException(
						targetClass,
						"step '" + current.stepName() + "' expects payload of type "
								+ binding.payloadType().getName()
								+ ", which is incompatible with previous step '" + previous.stepName()
								+ "' return type " + prevReturnType.getName()
				);
			}
		}
	}

	private List<RegisteredStep> linkSteps(
			String workflowName,
			Object beanProxy,
			List<StepDraft> sortedDrafts
	) {
		RegisteredStep[] linked = new RegisteredStep[sortedDrafts.size()];
		String nextStepName = null;
		String nextAlwaysExecute = null;

		for (int i = sortedDrafts.size() - 1; i >= 0; i--) {
			StepDraft draft = sortedDrafts.get(i);
			linked[i] = new RegisteredStep(
					new StepKey(workflowName, draft.stepName()),
					draft.order(),
					beanProxy,
					draft.invocableMethod(),
					draft.parameterBinding(),
					draft.returnType(),
					draft.retryPolicy(),
					draft.alwaysExecute(),
					nextStepName,
					nextAlwaysExecute
			);
			nextStepName = draft.stepName();
			if (draft.alwaysExecute()) {
				nextAlwaysExecute = draft.stepName();
			}
		}

		return List.of(linked);
	}

	private record StepDraft(
			String stepName,
			int order,
			Method invocableMethod,
			RegisteredStep.ParameterBinding parameterBinding,
			Class<?> returnType,
			StepRetryPolicy retryPolicy,
			boolean alwaysExecute
	) {}
}
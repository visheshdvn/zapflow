package com.zapflow.internal.models;

import java.util.UUID;

public record LeaseKey(
		UUID workflowId,
		long fencingToken
)
{}
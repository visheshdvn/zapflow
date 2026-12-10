package com.zapflow.api.exception;

public class WorkflowNotFoundException extends ZapflowException
{
	public WorkflowNotFoundException(String message)
	{
		super(message);
	}

	public WorkflowNotFoundException(String message, Throwable cause)
	{
		super(message, cause);
	}
}

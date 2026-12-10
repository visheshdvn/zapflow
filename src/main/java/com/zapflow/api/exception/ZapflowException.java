package com.zapflow.api.exception;

/**
 * Base unchecked exception for all public ZapFlow API errors.
 */
public class ZapflowException extends RuntimeException {

	public ZapflowException(String message) {
		super(message);
	}

	public ZapflowException(String message, Throwable cause) {
		super(message, cause);
	}
}
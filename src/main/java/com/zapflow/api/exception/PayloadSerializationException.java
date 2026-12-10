package com.zapflow.api.exception;

public class PayloadSerializationException extends ZapflowException {

	public PayloadSerializationException(String message) {
		super(message);
	}

	public PayloadSerializationException(String message, Throwable cause) {
		super(message, cause);
	}
}
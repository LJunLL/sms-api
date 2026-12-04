package com.studentmanagement.sms_api.exception;

public class AiProcessingException extends RuntimeException {
    public AiProcessingException(String message, Throwable cause) {
        super(message, cause);
    }
}

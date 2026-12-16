package com.yq.travel.framework.exception;

public class ReflectionException extends RuntimeException {

    private static final long serialVersionUID = -7397005762754011773L;

    public ReflectionException() {
        super();
    }

    public ReflectionException(String message) {
        super(message);
    }

    public ReflectionException(String message, Throwable cause) {
        super(message, cause);
    }

    public ReflectionException(Throwable cause) {
        super(cause);
    }

}

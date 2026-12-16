package com.yq.travel.framework.exception;

public class ApplicationSystemException extends RuntimeException {

    private static final long serialVersionUID = -810385973171477724L;

    public ApplicationSystemException(String messageText) {
        super(messageText);
    }

    public ApplicationSystemException(Exception e) {
        super(e);
    }

    public ApplicationSystemException(String messageText, Exception e) {
        super(messageText, e);
    }
}

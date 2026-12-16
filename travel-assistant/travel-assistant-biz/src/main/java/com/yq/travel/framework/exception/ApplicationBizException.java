package com.yq.travel.framework.exception;

/**
 * 应用业务异常
 */
public class ApplicationBizException extends MessageCodeTextIdentityException {

    private static final long serialVersionUID = 5343306533801403801L;

    private static final String DEFAULT_MESSAGE_CODE = "1";

    public ApplicationBizException(String messageCode, String messageText) {
        super(messageCode, messageText);
    }

    public ApplicationBizException(String messageText) {
        super(DEFAULT_MESSAGE_CODE, messageText);
    }
}

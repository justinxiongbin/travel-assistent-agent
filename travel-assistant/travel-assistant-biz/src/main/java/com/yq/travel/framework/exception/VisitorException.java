package com.yq.travel.framework.exception;

/** 仅包装允许直接反馈给游客的提示。 */
public final class VisitorException extends RuntimeException {
    private final int status;

    public VisitorException(int status, String message) {
        super(message);
        this.status = status;
    }

    public int status() { return status; }
}

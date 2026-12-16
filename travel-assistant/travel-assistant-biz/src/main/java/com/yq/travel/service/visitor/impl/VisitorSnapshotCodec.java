package com.yq.travel.service.visitor.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

/** 仅用于数据库快照，与管理端 ID、日期、金额等 JSON 展示设置隔离。 */
final class VisitorSnapshotCodec {
    private static final ObjectMapper JSON = new ObjectMapper()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);

    private VisitorSnapshotCodec() {}

    static String encode(Object data) {
        try {
            return JSON.writeValueAsString(data);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Cannot store visitor snapshot", ex);
        }
    }

    static <T> T decode(String data, Class<T> type) {
        try {
            return JSON.readValue(data, type);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Cannot read visitor snapshot", ex);
        }
    }
}

package io.mockx.service.service.protocol.log;

import io.mockx.service.service.protocol.log.RequestLogEvent;


public interface RequestLogSink {

    RequestLogSink NOOP = event -> {
    };

    void record(RequestLogEvent event);
}

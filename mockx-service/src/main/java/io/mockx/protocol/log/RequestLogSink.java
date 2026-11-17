package io.mockx.protocol.log;

public interface RequestLogSink {

    RequestLogSink NOOP = event -> {
    };

    void record(RequestLogEvent event);
}

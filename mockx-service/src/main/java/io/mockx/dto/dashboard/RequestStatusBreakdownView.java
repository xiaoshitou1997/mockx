package io.mockx.dto.dashboard;

import io.mockx.protocol.log.RequestLogStatus;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class RequestStatusBreakdownView {
    private RequestLogStatus status;
    private long count;
}

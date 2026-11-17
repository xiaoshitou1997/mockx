package io.mockx.dto.dashboard;

import io.mockx.enums.Protocol;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class ProtocolBreakdownView {
    private Protocol protocol;
    private long count;
}

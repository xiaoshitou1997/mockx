package io.mockx.dto.requestlog;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class RecordedStub {
    private Long endpointId;
    private Long sceneId;
}

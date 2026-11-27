package io.mockx.dto.requestlog;

import lombok.Data;

import jakarta.validation.constraints.Min;
import java.util.Map;

@Data
public class VerifyRequest {
    private Map<String, Object> condition;
    @Min(0)
    private Long minCount;
    @Min(0)
    private Long maxCount;
    @Min(0)
    private Long exactly;
    @Min(0)
    private Integer sinceMinutes;
}

package io.mockx.dto.requestlog;

import lombok.Data;

import jakarta.validation.constraints.Min;
import java.util.Map;

@Data
public class VerifyRequest {
    private Map<String, Object> condition;
    @Min(value = 0, message = "{validation.verify.minCount.min}")
    private Long minCount;
    @Min(value = 0, message = "{validation.verify.maxCount.min}")
    private Long maxCount;
    @Min(value = 0, message = "{validation.verify.exactly.min}")
    private Long exactly;
    @Min(value = 0, message = "{validation.verify.sinceMinutes.min}")
    private Integer sinceMinutes;
}

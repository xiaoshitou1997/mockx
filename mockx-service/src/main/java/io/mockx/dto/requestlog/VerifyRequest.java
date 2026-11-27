package io.mockx.dto.requestlog;

import lombok.Data;

import jakarta.validation.constraints.Min;
import java.util.Map;

@Data
public class VerifyRequest {
    private Map<String, Object> condition;
    @Min(value = 0, message = "minCount 不能小于 0")
    private Long minCount;
    @Min(value = 0, message = "maxCount 不能小于 0")
    private Long maxCount;
    @Min(value = 0, message = "exactly 不能小于 0")
    private Long exactly;
    @Min(value = 0, message = "sinceMinutes 不能小于 0")
    private Integer sinceMinutes;
}

package io.mockx.dto.requestlog;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class VerificationResult {
    private long matchedCount;
    private Long minCount;
    private Long maxCount;
    private Long exactly;
    private boolean matches;
}

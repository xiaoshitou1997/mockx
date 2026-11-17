package io.mockx.dto.dashboard;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@AllArgsConstructor
public class RequestTrendView {
    private LocalDateTime bucketStart;
    private long requests;
    private long matched;
    private long failed;
}

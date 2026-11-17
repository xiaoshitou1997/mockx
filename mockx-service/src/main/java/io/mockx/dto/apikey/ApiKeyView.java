package io.mockx.dto.apikey;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@AllArgsConstructor
public class ApiKeyView {
    private Long id;
    private String name;
    private String keyPrefix;
    private Boolean active;
    private LocalDateTime createdAt;
}

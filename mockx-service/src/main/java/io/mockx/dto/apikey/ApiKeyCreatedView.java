package io.mockx.dto.apikey;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class ApiKeyCreatedView {
    private Long id;
    private String name;
    private String key;
    private String message;
}

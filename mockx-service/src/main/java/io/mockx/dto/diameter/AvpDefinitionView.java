package io.mockx.dto.diameter;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class AvpDefinitionView {
    private String name;
    private int code;
    private String type;
    private long vendorId;
}

package io.mockx.service.service.protocol.radius;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;


@Data
@AllArgsConstructor
@NoArgsConstructor
public class RadiusAttribute {

    private int type;

    private byte[] value;

    public String valueAsString() {
        return value == null ? "" : new String(value, java.nio.charset.StandardCharsets.UTF_8);
    }
}

package io.mockx.service.service.protocol.radius;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;
import io.mockx.service.service.protocol.radius.RadiusAttribute;


@Data
@AllArgsConstructor
@NoArgsConstructor
public class RadiusPacket {

    private int code;

    private int identifier;

    private byte[] authenticator = new byte[16];

    private List<RadiusAttribute> attributes = new ArrayList<>();
}

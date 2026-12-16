package io.mockx.service.service.protocol.smpp;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;


@Data
@AllArgsConstructor
@NoArgsConstructor
public class SmppPdu {
    private int commandId;
    private int commandStatus;
    private int sequenceNumber;
    private byte[] body;
}

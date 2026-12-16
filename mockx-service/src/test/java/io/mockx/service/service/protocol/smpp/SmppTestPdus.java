package io.mockx.service.service.protocol.smpp;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import io.mockx.service.service.protocol.smpp.SmppPdu;
import io.mockx.service.service.protocol.smpp.SmppProtocol;

public final class SmppTestPdus {

    private SmppTestPdus() {
    }

    public static SmppPdu bind(int sequence) {
        return bind(SmppProtocol.BIND_TRANSCEIVER, sequence);
    }

    public static SmppPdu bind(int commandId, int sequence) {
        return new SmppPdu(commandId, 0, sequence,
                body("client", "secret", "", 0x34, 0, 0, ""));
    }

    public static SmppPdu submit(int sequence, String source, String destination, String message) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream output = new DataOutputStream(bytes)) {
            cstring(output, "");
            output.writeByte(1);
            output.writeByte(1);
            cstring(output, source);
            output.writeByte(1);
            output.writeByte(1);
            cstring(output, destination);
            output.writeByte(0);
            output.writeByte(0);
            output.writeByte(0);
            cstring(output, "");
            cstring(output, "");
            output.writeByte(1);
            output.writeByte(0);
            output.writeByte(0);
            output.writeByte(0);
            byte[] messageBytes = message.getBytes(StandardCharsets.ISO_8859_1);
            output.writeByte(messageBytes.length);
            output.write(messageBytes);
            output.writeShort(SmppProtocol.TLV_RECEIPTED_MESSAGE_ID);
            output.writeShort(4);
            output.write("abc\0".getBytes(StandardCharsets.ISO_8859_1));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return new SmppPdu(SmppProtocol.SUBMIT_SM, 0, sequence, bytes.toByteArray());
    }

    public static SmppPdu empty(int commandId, int sequence) {
        return new SmppPdu(commandId, 0, sequence, new byte[0]);
    }

    private static byte[] body(Object... values) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream output = new DataOutputStream(bytes)) {
            for (Object value : values) {
                if (value instanceof Number) output.writeByte(((Number) value).intValue());
                else cstring(output, String.valueOf(value));
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return bytes.toByteArray();
    }

    private static void cstring(DataOutputStream output, String value) throws IOException {
        output.write(value.getBytes(StandardCharsets.ISO_8859_1));
        output.writeByte(0);
    }
}

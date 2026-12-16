package io.mockx.service.service.protocol.ldap;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import io.mockx.service.service.protocol.ldap.LdapProtocol;

public final class BerWriter {

    private final ByteArrayOutputStream buffer = new ByteArrayOutputStream();

    public void writeTag(int tag) {
        if ((tag & 0x1F) == 0x1F) {
            buffer.write(tag & 0xE0);
            buffer.write(tag & 0x7F);
        } else {
            buffer.write(tag);
        }
    }

    public void writeLength(int length) {
        if (length < 0x80) {
            buffer.write(length);
            return;
        }
        int bytes = lengthBytes(length);
        buffer.write(0x80 | bytes);
        for (int i = bytes - 1; i >= 0; i--) {
            buffer.write((length >> (8 * i)) & 0xFF);
        }
    }

    public void writeInteger(int tag, long value) {
        writeTag(tag);
        int contentBytes = integerBytes(value);
        writeLength(contentBytes);
        for (int i = contentBytes - 1; i >= 0; i--) {
            buffer.write((int) ((value >> (8 * i)) & 0xFF));
        }
    }

    public void writeEnumerated(int value) {
        writeInteger(LdapProtocol.BER_ENUMERATED, value);
    }

    public void writeBoolean(boolean value) {
        writeTag(LdapProtocol.BER_BOOLEAN);
        writeLength(1);
        buffer.write(value ? 0xFF : 0x00);
    }

    public void writeOctetString(String value) {
        writeTag(LdapProtocol.BER_OCTET_STRING);
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        writeLength(bytes.length);
        buffer.write(bytes, 0, bytes.length);
    }

    public void writeRaw(int tag, byte[] content) {
        writeTag(tag);
        writeLength(content.length);
        buffer.write(content, 0, content.length);
    }

    public void writeRawBytes(byte[] bytes) {
        buffer.write(bytes, 0, bytes.length);
    }

    public void writeLengthAndBytes(byte[] content) {
        writeLength(content.length);
        buffer.write(content, 0, content.length);
    }

    public byte[] toByteArray() {
        return buffer.toByteArray();
    }

    private static int lengthBytes(int length) {
        if (length <= 0xFF) {
            return 1;
        }
        if (length <= 0xFFFF) {
            return 2;
        }
        if (length <= 0xFFFFFF) {
            return 3;
        }
        return 4;
    }

    private static int integerBytes(long value) {
        int bytes = 1;
        while ((value >> (8 * bytes)) != 0 && bytes < 8) {
            bytes++;
        }
        return bytes;
    }
}

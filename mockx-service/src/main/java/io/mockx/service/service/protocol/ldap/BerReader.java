package io.mockx.service.service.protocol.ldap;


import io.mockx.service.service.protocol.ldap.LdapProtocol;

public final class BerReader {

    private static final int SINGLE_BYTE_TAG_MASK = 0x1F;

    private final byte[] data;
    private final int limit;
    private int position;

    public BerReader(byte[] data, int offset, int length) {
        this.data = data;
        this.position = offset;
        this.limit = offset + length;
    }

    public int position() {
        return position;
    }

    public void position(int newPosition) {
        if (newPosition > limit) {
            throw new IllegalArgumentException("BER position overruns buffer");
        }
        this.position = newPosition;
    }

    public int available() {
        return limit - position;
    }

    public int[] readTag() {
        if (available() < 1) {
            return null;
        }
        int first = data[position] & 0xFF;
        if ((first & SINGLE_BYTE_TAG_MASK) == SINGLE_BYTE_TAG_MASK) {
            if (available() < 2) {
                return null;
            }
            int second = data[position + 1] & 0xFF;
            position += 2;
            return new int[]{(first & 0xE0) | (second & 0x7F), 2};
        }
        position += 1;
        return new int[]{first, 1};
    }

    public int readLength() {
        if (available() < 1) {
            return -1;
        }
        int first = data[position] & 0xFF;
        if (first < 0x80) {
            position += 1;
            return first;
        }
        int byteCount = first & 0x7F;
        if (byteCount == 0 || byteCount > 4 || available() < 1 + byteCount) {
            throw new IllegalArgumentException("Invalid BER length");
        }
        long length = 0;
        for (int i = 1; i <= byteCount; i++) {
            length = (length << 8) | (data[position + i] & 0xFF);
        }
        if (length > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("BER length overflow");
        }
        position += 1 + byteCount;
        return (int) length;
    }

    public long readInteger(int expectedTag) {
        int[] tag = readTag();
        if (tag == null || tag[0] != expectedTag) {
            throw new IllegalArgumentException("Expected INTEGER tag");
        }
        int length = readLength();
        if (length <= 0 || length > 8) {
            throw new IllegalArgumentException("Invalid INTEGER length");
        }
        requireAvailable(length);
        long value = 0;
        for (int i = 0; i < length; i++) {
            value = (value << 8) | (data[position++] & 0xFF);
        }
        return value;
    }

    public boolean readBoolean() {
        int[] tag = readTag();
        if (tag == null || tag[0] != LdapProtocol.BER_BOOLEAN) {
            throw new IllegalArgumentException("Expected BOOLEAN tag");
        }
        int length = readLength();
        if (length != 1) {
            throw new IllegalArgumentException("Invalid BOOLEAN length");
        }
        requireAvailable(1);
        return (data[position++] & 0xFF) != 0;
    }

    public String readOctetString() {
        int[] tag = readTag();
        if (tag == null) {
            throw new IllegalArgumentException("Missing OCTET STRING");
        }
        return readOctetStringBody();
    }

    public String readOctetStringBody() {
        int length = readLength();
        if (length < 0) {
            throw new IllegalArgumentException("Invalid OCTET STRING length");
        }
        requireAvailable(length);
        byte[] bytes = new byte[length];
        System.arraycopy(data, position, bytes, 0, length);
        position += length;
        return new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
    }

    public void skipValue() {
        int length = readLength();
        if (length < 0) {
            throw new IllegalArgumentException("Invalid skip length");
        }
        requireAvailable(length);
        position += length;
    }

    public String readString(int length) {
        if (length < 0) {
            throw new IllegalArgumentException("Invalid string length");
        }
        requireAvailable(length);
        byte[] bytes = new byte[length];
        System.arraycopy(data, position, bytes, 0, length);
        position += length;
        return new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
    }

    public byte peekByte() {
        if (available() < 1) {
            throw new IllegalArgumentException("No byte to peek");
        }
        return data[position];
    }

    private void requireAvailable(int count) {
        if (available() < count) {
            throw new IllegalArgumentException("BER content overruns buffer");
        }
    }
}

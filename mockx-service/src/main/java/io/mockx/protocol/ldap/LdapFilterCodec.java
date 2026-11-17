package io.mockx.protocol.ldap;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * LDAP 搜索过滤器解码:支持 presence / equality / substring / and / or / not,
 * 解码为可读字符串如 {@code (|(uid=alice)(uid=bob))},供 Scene 条件匹配。
 */
public final class LdapFilterCodec {

    private static final int FILTER_AND = 0xA0;
    private static final int FILTER_OR = 0xA1;
    private static final int FILTER_NOT = 0xA2;
    private static final int FILTER_EQUALITY = 0xA3;
    private static final int FILTER_SUBSTRING = 0xA4;
    private static final int FILTER_GREATER = 0xA5;
    private static final int FILTER_LESS = 0xA6;
    private static final int FILTER_PRESENCE = 0x87;
    private static final int FILTER_APPROX = 0xA8;
    private static final int FILTER_EXTENSIBLE = 0xA9;

    private LdapFilterCodec() {
    }

    /**
     * 从 BER 读取并解析过滤器,返回可读字符串;解析失败返回原始描述。
     */
    public static String decodeFilter(BerReader reader) {
        try {
            Object filter = parseFilter(reader);
            return String.valueOf(filter);
        } catch (Exception e) {
            return "(unknown-filter)";
        }
    }

    private static Object parseFilter(BerReader reader) {
        int[] tag = reader.readTag();
        if (tag == null) {
            throw new IllegalArgumentException("Missing filter");
        }
        switch (tag[0]) {
            case FILTER_AND:
            case FILTER_OR: {
                int length = reader.readLength();
                int end = reader.position() + length;
                List<Object> children = new ArrayList<>();
                while (reader.position() < end) {
                    children.add(parseFilter(reader));
                }
                String joiner = tag[0] == FILTER_AND ? "&" : "|";
                StringBuilder sb = new StringBuilder("(").append(joiner);
                for (Object child : children) {
                    sb.append(child);
                }
                return sb.append(')').toString();
            }
            case FILTER_NOT: {
                int length = reader.readLength();
                int end = reader.position() + length;
                Object child = parseFilter(reader);
                reader.position(end);
                return "(!" + child + ")";
            }
            case FILTER_EQUALITY: {
                int length = reader.readLength();
                int end = reader.position() + length;
                String attr = reader.readOctetString();
                String value = reader.readOctetString();
                reader.position(end);
                return "(" + attr + "=" + value + ")";
            }
            case FILTER_SUBSTRING: {
                int length = reader.readLength();
                int end = reader.position() + length;
                String attr = reader.readOctetString();
                StringBuilder value = new StringBuilder();
                int[] subTag = reader.readTag();
                if (subTag != null && subTag[0] == LdapConstants.BER_SEQUENCE) {
                    int subLength = reader.readLength();
                    int subEnd = reader.position() + subLength;
                    while (reader.position() < subEnd) {
                        int[] partTag = reader.readTag();
                        if (partTag == null) {
                            break;
                        }
                        int partLength = reader.readLength();
                        if (partTag[0] == 0x80) {
                            value.append(reader.readString(partLength)).append('*');
                        } else if (partTag[0] == 0x81) {
                            if (value.length() == 0) {
                                value.append('*');
                            }
                            value.append(reader.readString(partLength));
                        } else {
                            reader.position(reader.position() + partLength);
                        }
                    }
                }
                reader.position(end);
                return "(" + attr + "=" + value + ")";
            }
            case FILTER_PRESENCE: {
                int length = reader.readLength();
                return "(" + reader.readString(length) + "=*)";
            }
            case FILTER_GREATER: {
                int length = reader.readLength();
                int end = reader.position() + length;
                String attr = reader.readOctetString();
                String value = reader.readOctetString();
                reader.position(end);
                return "(" + attr + ">=" + value + ")";
            }
            case FILTER_LESS: {
                int length = reader.readLength();
                int end = reader.position() + length;
                String attr = reader.readOctetString();
                String value = reader.readOctetString();
                reader.position(end);
                return "(" + attr + "<=" + value + ")";
            }
            case FILTER_APPROX: {
                int length = reader.readLength();
                int end = reader.position() + length;
                String attr = reader.readOctetString();
                String value = reader.readOctetString();
                reader.position(end);
                return "(" + attr + "~=" + value + ")";
            }
            default: {
                // extensibleMatch 等未知形式:跳过
                reader.skipValue();
                return "(extensible)";
            }
        }
    }
}

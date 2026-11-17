package io.mockx.protocol.ldap;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * LDAP BER 编解码:LDAPMessage ::= SEQUENCE { messageID, protocolOp, [10] controls }。
 * 解码产物为扁平字段 Map(走 Scene 匹配),编码从场景 responsePayload 组装 BER。
 */
public final class LdapBerCodec {

    private LdapBerCodec() {
    }

    /**
     * 从 BER 字节解出一条 LDAPMessage。返回 null 表示数据不完整(需要更多字节)。
     */
    public static LdapMessage decode(byte[] data) {
        BerReader reader = new BerReader(data, 0, data.length);
        int[] tag = reader.readTag();
        if (tag == null) {
            return null;
        }
        if (tag[0] != LdapConstants.BER_SEQUENCE) {
            throw new IllegalArgumentException("LDAP message must be a SEQUENCE");
        }
        int contentLength = reader.readLength();
        if (contentLength < 0 || reader.available() < contentLength) {
            return null;
        }
        int messageId = (int) reader.readInteger(LdapConstants.BER_INTEGER);

        int[] opTag = reader.readTag();
        if (opTag == null) {
            throw new IllegalArgumentException("Missing protocolOp");
        }
        int opContentLength = reader.readLength();
        Map<String, Object> fields = decodeOperation(opTag[0], reader, opContentLength);

        return new LdapMessage(messageId, opTag[0], fields);
    }

    private static Map<String, Object> decodeOperation(int tag, BerReader reader, int length) {
        Map<String, Object> fields = new LinkedHashMap<>();
        int end = reader.position() + length;
        if (tag == LdapConstants.BIND_REQUEST) {
            fields.put("version", (int) reader.readInteger(LdapConstants.BER_INTEGER));
            fields.put("name", reader.readOctetString());
            int[] authTag = reader.readTag();
            if (authTag != null && authTag[0] == LdapConstants.BER_SIMPLE_AUTH_TAG) {
                fields.put("authentication", "simple");
                fields.put("password", reader.readOctetStringBody());
            } else if (authTag != null) {
                // [3] sasl — 跳过
                fields.put("authentication", "sasl");
                reader.skipValue();
            }
        } else if (tag == LdapConstants.SEARCH_REQUEST) {
            fields.put("base_dn", reader.readOctetString());
            fields.put("scope", (int) reader.readInteger(LdapConstants.BER_ENUMERATED));
            fields.put("deref_aliases", (int) reader.readInteger(LdapConstants.BER_ENUMERATED));
            fields.put("size_limit", (int) reader.readInteger(LdapConstants.BER_INTEGER));
            fields.put("time_limit", (int) reader.readInteger(LdapConstants.BER_INTEGER));
            fields.put("types_only", reader.readBoolean());
            fields.put("filter", LdapFilterCodec.decodeFilter(reader));
            fields.put("attributes", decodeAttributeList(reader, end));
        } else if (tag == LdapConstants.UNBIND_REQUEST) {
            // 无字段
        } else if (tag == LdapConstants.COMPARE_REQUEST) {
            fields.put("entry_dn", reader.readOctetString());
            // AttributeValueAssertion ::= SEQUENCE { attributeDesc, assertionValue }
            int[] avaTag = reader.readTag();
            if (avaTag == null || avaTag[0] != LdapConstants.BER_SEQUENCE) {
                throw new IllegalArgumentException("Compare request requires AVA SEQUENCE");
            }
            reader.readLength();
            fields.put("attribute", reader.readOctetString());
            fields.put("value", reader.readOctetString());
        } else if (tag == LdapConstants.ABANDON_REQUEST) {
            fields.put("abandon_id", (int) reader.readInteger(LdapConstants.BER_INTEGER));
        } else if (tag == LdapConstants.EXTENDED_REQUEST) {
            reader.position(end);
        } else {
            // 其余写操作:整体跳过(handler 以 unwillingToPerform 应答)
            reader.position(end);
        }
        if (reader.position() > end) {
            throw new IllegalArgumentException("Operation content overruns");
        }
        return fields;
    }

    private static List<String> decodeAttributeList(BerReader reader, int end) {
        List<String> attributes = new ArrayList<>();
        int[] listTag = reader.readTag();
        if (listTag == null || listTag[0] != LdapConstants.BER_SEQUENCE) {
            return attributes;
        }
        int length = reader.readLength();
        int listEnd = reader.position() + length;
        while (reader.position() < listEnd) {
            attributes.add(reader.readOctetString());
        }
        return attributes;
    }

    /**
     * 编码响应:search 请求输出 N 条 entry 消息 + 1 条 done 消息(各自独立的 LDAPMessage),
     * 其余操作输出单条响应消息。返回可直接写回 channel 的完整字节流。
     */
    public static byte[] encodeResponse(int messageId, int requestTag, Map<String, Object> response) {
        int resultCode = LdapConstants.resultCode(response.get("result_code"), LdapConstants.SUCCESS);
        String matchedDn = stringValue(response.get("matched_dn"), "");
        String diagnostic = stringValue(response.get("diagnostic_message"),
                LdapConstants.resultMessage(resultCode));

        int responseTag = LdapConstants.responseTag(requestTag);
        if (requestTag == LdapConstants.SEARCH_REQUEST) {
            return encodeSearchResponse(messageId, response, resultCode, matchedDn, diagnostic);
        }
        BerWriter message = new BerWriter();
        message.writeInteger(LdapConstants.BER_INTEGER, messageId);
        BerWriter op = new BerWriter();
        writeLdapResult(op, resultCode, matchedDn, diagnostic);
        message.writeRaw(responseTag, op.toByteArray());
        return wrapMessage(message.toByteArray());
    }

    private static byte[] encodeSearchResponse(int messageId, Map<String, Object> response,
                                               int resultCode, String matchedDn, String diagnostic) {
        java.io.ByteArrayOutputStream stream = new java.io.ByteArrayOutputStream();
        Object entriesValue = response.get("entries");
        if (entriesValue instanceof List) {
            for (Object item : (List<?>) entriesValue) {
                if (item instanceof Map) {
                    byte[] entryBytes = encodeSearchEntry(messageId, (Map<String, Object>) item);
                    stream.write(entryBytes, 0, entryBytes.length);
                }
            }
        }
        BerWriter doneMessage = new BerWriter();
        doneMessage.writeInteger(LdapConstants.BER_INTEGER, messageId);
        BerWriter done = new BerWriter();
        writeLdapResult(done, resultCode, matchedDn, diagnostic);
        doneMessage.writeRaw(LdapConstants.SEARCH_RESULT_DONE, done.toByteArray());
        byte[] doneBytes = wrapMessage(doneMessage.toByteArray());
        stream.write(doneBytes, 0, doneBytes.length);
        return stream.toByteArray();
    }

    @SuppressWarnings("unchecked")
    private static byte[] encodeSearchEntry(int messageId, Map<String, Object> entry) {
        String dn = stringValue(entry.get("dn"), "");
        BerWriter entryWriter = new BerWriter();
        entryWriter.writeOctetString(dn);
        // PartialAttributeList ::= SEQUENCE OF PartialAttribute
        BerWriter attributesBody = new BerWriter();
        Object attrsValue = entry.get("attributes");
        if (attrsValue instanceof Map) {
            Map<String, Object> attrs = (Map<String, Object>) attrsValue;
            for (Map.Entry<String, Object> attr : attrs.entrySet()) {
                writeAttribute(attributesBody, attr.getKey(), attr.getValue());
            }
        }
        entryWriter.writeRaw(LdapConstants.BER_SEQUENCE, attributesBody.toByteArray());

        BerWriter message = new BerWriter();
        message.writeInteger(LdapConstants.BER_INTEGER, messageId);
        message.writeRaw(LdapConstants.SEARCH_RESULT_ENTRY, entryWriter.toByteArray());
        return wrapMessage(message.toByteArray());
    }

    /**
     * 用外层 SEQUENCE 包出一条完整 LDAPMessage 字节流。
     */
    private static byte[] wrapMessage(byte[] messageBody) {
        BerWriter outer = new BerWriter();
        outer.writeTag(LdapConstants.BER_SEQUENCE);
        outer.writeLengthAndBytes(messageBody);
        return outer.toByteArray();
    }

    private static void writeAttribute(BerWriter body, String name, Object value) {
        BerWriter attribute = new BerWriter();
        attribute.writeOctetString(name);
        BerWriter valuesBody = new BerWriter();
        if (value instanceof List) {
            for (Object item : (List<?>) value) {
                valuesBody.writeOctetString(String.valueOf(item));
            }
        } else {
            valuesBody.writeOctetString(String.valueOf(value));
        }
        attribute.writeRaw(LdapConstants.BER_SET, valuesBody.toByteArray());
        body.writeRaw(LdapConstants.BER_SEQUENCE, attribute.toByteArray());
    }

    private static void writeLdapResult(BerWriter op, int resultCode, String matchedDn, String diagnostic) {
        op.writeEnumerated(resultCode);
        op.writeOctetString(matchedDn);
        op.writeOctetString(diagnostic);
    }

    private static String stringValue(Object value, String defaultValue) {
        return value == null ? defaultValue : String.valueOf(value);
    }
}

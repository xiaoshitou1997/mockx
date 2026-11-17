package io.mockx.protocol.ldap;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class LdapMessage {

    private int messageId;

    /** protocolOp 的 BER tag,如 0x60=bind / 0x63=search。 */
    private int operationTag;

    /** 解码后的扁平字段(name/password/base_dn/filter/attributes...)。 */
    private Map<String, Object> fields;
}

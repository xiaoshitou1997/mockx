package io.mockx.service.service.protocol.ldap;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;


@Data
@AllArgsConstructor
@NoArgsConstructor
public class LdapMessage {

    private int messageId;

    private int operationTag;

    private Map<String, Object> fields;
}

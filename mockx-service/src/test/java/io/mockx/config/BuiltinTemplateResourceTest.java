package io.mockx.config;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.mockx.dto.template.ServerTemplate;
import io.mockx.enums.Protocol;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BuiltinTemplateResourceTest {

    private static final Set<String> FIRST_VERSION_TEMPLATE_NAMES = new HashSet<>();
    private static final ObjectMapper MAPPER = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    static {
        FIRST_VERSION_TEMPLATE_NAMES.add("SMS 短信平台");
        FIRST_VERSION_TEMPLATE_NAMES.add("3A 认证授权计费");
        FIRST_VERSION_TEMPLATE_NAMES.add("OAuth2 OIDC Provider");
        FIRST_VERSION_TEMPLATE_NAMES.add("GBA BSF Bootstrapping");
        FIRST_VERSION_TEMPLATE_NAMES.add("DRA 双信令认证");
        FIRST_VERSION_TEMPLATE_NAMES.add("Diameter Gy 在线计费");
        FIRST_VERSION_TEMPLATE_NAMES.add("SNMP 网络设备");
        FIRST_VERSION_TEMPLATE_NAMES.add("CoAP 传感器");
        FIRST_VERSION_TEMPLATE_NAMES.add("GAT1400 视图库");
    }

    @Test
    void builtinTemplatesAreValidAndCoverSupportedProtocols() throws Exception {
        Resource[] resources = new PathMatchingResourcePatternResolver().getResources("classpath:templates/*.json");
        Set<Protocol> protocols = new HashSet<>();
        Set<String> names = new HashSet<>();

        for (Resource resource : resources) {
            try (InputStream input = resource.getInputStream()) {
                ServerTemplate template = MAPPER.readValue(input, ServerTemplate.class);
                assertNotNull(template.getName(), resource.getFilename());
                assertFalse(template.getEndpoints().isEmpty(), resource.getFilename());
                names.add(template.getName());
                protocols.add(Protocol.valueOf(template.getProtocol()));
            }
        }

        assertTrue(names.containsAll(FIRST_VERSION_TEMPLATE_NAMES));
        assertTrue(protocols.contains(Protocol.HTTP));
        assertTrue(protocols.contains(Protocol.COAP));
        assertTrue(protocols.contains(Protocol.SNMP));
        assertTrue(protocols.contains(Protocol.DIAMETER));
        // V2.8 移除 MQTT 模板后，内置模板协议族为 HTTP/COAP/SNMP/DIAMETER 四族
        assertTrue(protocols.size() >= 4);
    }
}

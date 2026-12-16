package io.mockx.service.config;

import io.mockx.service.entity.enums.ProtocolEnum;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

class BuiltinTemplateSeedMigrationTest {

    private static final Path MIGRATION = Path.of("src/main/resources/db/migration/V15__seed_builtin_templates.sql");

    private static final List<String> REQUIRED_TEMPLATE_NAMES = List.of(
            "SMS 短信平台", "3A 认证授权计费", "OAuth2 OIDC Provider", "GBA BSF Bootstrapping",
            "DRA 双信令认证", "Diameter Gy 在线计费", "SNMP 网络设备", "CoAP 传感器",
            "GAT1400 视图库", "Echo API", "Diameter EAP AAA 认证");

    @Test
    void seedMigrationCoversAllBuiltinTemplatesAndProtocols() throws IOException {
        String sql = Files.readString(MIGRATION, StandardCharsets.UTF_8);
        String headerBlock = sql.substring(sql.indexOf("-- 1) Template headers."), sql.indexOf("-- 2) Endpoints"));

        Set<String> names = new HashSet<>();
        Set<ProtocolEnum> protocols = new HashSet<>();
        Matcher matcher = Pattern.compile("\\('((?:[^']|'')+)', '(?:[^']|'')*', '([A-Z]+)'").matcher(headerBlock);
        while (matcher.find()) {
            names.add(matcher.group(1).replace("''", "'"));
            protocols.add(ProtocolEnum.valueOf(matcher.group(2)));
        }

        assertThat(names).as("V15 必须播种全部 11 个内置模板").hasSize(11);
        assertThat(names).containsAll(REQUIRED_TEMPLATE_NAMES);
        assertThat(protocols).contains(ProtocolEnum.HTTP, ProtocolEnum.COAP, ProtocolEnum.SNMP, ProtocolEnum.DIAMETER);
        assertThat(sql).contains("where not exists");
        assertThat(sql).contains("'SYSTEM', 'BUILTIN'");
    }
}
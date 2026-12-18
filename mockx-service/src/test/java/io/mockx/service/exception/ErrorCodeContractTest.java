package io.mockx.service.exception;

import io.mockx.common.error.CommonErrorCodeEnum;
import io.mockx.common.error.ErrorCode;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import io.mockx.service.exception.AdminErrorCodeEnum;
import io.mockx.service.exception.AgentErrorCodeEnum;
import io.mockx.service.exception.AnnouncementErrorCodeEnum;
import io.mockx.service.exception.ApiKeyErrorCodeEnum;
import io.mockx.service.exception.AttachmentErrorCodeEnum;
import io.mockx.service.exception.ConversationErrorCodeEnum;
import io.mockx.service.exception.DictErrorCodeEnum;
import io.mockx.service.exception.EndpointErrorCodeEnum;
import io.mockx.service.exception.LlmErrorCodeEnum;
import io.mockx.service.exception.MessageErrorCodeEnum;
import io.mockx.service.exception.MockPlanErrorCodeEnum;
import io.mockx.service.exception.OssErrorCodeEnum;
import io.mockx.service.exception.PromptErrorCodeEnum;
import io.mockx.service.exception.RequestLogErrorCodeEnum;
import io.mockx.service.exception.SceneErrorCodeEnum;
import io.mockx.service.exception.ScriptErrorCodeEnum;
import io.mockx.service.exception.ServerErrorCodeEnum;
import io.mockx.service.exception.TemplateErrorCodeEnum;
import io.mockx.service.exception.UserErrorCodeEnum;
import io.mockx.service.exception.WorkspaceErrorCodeEnum;

class ErrorCodeContractTest {

    private static final Map<Class<? extends Enum<?>>, Integer> DOMAIN_TABLE = Map.ofEntries(
            Map.entry(CommonErrorCodeEnum.class, 100),
            Map.entry(WorkspaceErrorCodeEnum.class, 101),
            Map.entry(ServerErrorCodeEnum.class, 102),
            Map.entry(EndpointErrorCodeEnum.class, 103),
            Map.entry(SceneErrorCodeEnum.class, 104),
            Map.entry(ConversationErrorCodeEnum.class, 105),
            Map.entry(MessageErrorCodeEnum.class, 106),
            Map.entry(AttachmentErrorCodeEnum.class, 107),
            Map.entry(TemplateErrorCodeEnum.class, 108),
            Map.entry(UserErrorCodeEnum.class, 109),
            Map.entry(AdminErrorCodeEnum.class, 111),
            Map.entry(LlmErrorCodeEnum.class, 112),
            Map.entry(AgentErrorCodeEnum.class, 113),
            Map.entry(MockPlanErrorCodeEnum.class, 114),
            Map.entry(PromptErrorCodeEnum.class, 115),
            Map.entry(ScriptErrorCodeEnum.class, 116),
            Map.entry(OssErrorCodeEnum.class, 117),
            Map.entry(ApiKeyErrorCodeEnum.class, 118),
            Map.entry(RequestLogErrorCodeEnum.class, 119),
            Map.entry(DictErrorCodeEnum.class, 120),
            Map.entry(AnnouncementErrorCodeEnum.class, 121));

    private static final Properties ZH = loadBundle("messages_zh_CN.properties");
    private static final Properties EN = loadBundle("messages_en_US.properties");

    private static List<Class<? extends Enum<?>>> discoverErrorEnums() throws IOException {
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        Set<Resource> resources = new HashSet<>(List.of(
                resolver.getResources("classpath*:io/mockx/service/exception/*ErrorCodeEnum.class")));
        resources.addAll(List.of(resolver.getResources(
                "classpath*:io/mockx/common/error/*ErrorCodeEnum.class")));
        List<Class<? extends Enum<?>>> discovered = new ArrayList<>();
        for (Resource resource : resources) {
            String className = resource.getURL().toString()
                    .replaceFirst(".*io/mockx/", "io.mockx.")
                    .replace('/', '.')
                    .replace(".class", "");
            try {
                Class<?> type = Class.forName(className);
                if (type.isEnum() && ErrorCode.class.isAssignableFrom(type)) {
                    @SuppressWarnings({"unchecked", "rawtypes"})
                    Class<? extends Enum<?>> enumType = (Class<? extends Enum<?>>) (Class) type;
                    discovered.add(enumType);
                }
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException("Cannot load error enum: " + className, e);
            }
        }
        return discovered;
    }

    @Test
    void everyErrorEnumIsRegisteredInDomainTable() throws IOException {
        List<Class<? extends Enum<?>>> discovered = discoverErrorEnums();
        assertThat(discovered).as("discovered enums").containsExactlyInAnyOrderElementsOf(DOMAIN_TABLE.keySet());
    }

    @Test
    void codesAreSixDigitAndGloballyUnique() {
        Set<Integer> seen = new HashSet<>();
        for (Class<? extends Enum<?>> type : DOMAIN_TABLE.keySet()) {
            for (Enum<?> constant : type.getEnumConstants()) {
                ErrorCode code = (ErrorCode) constant;
                assertThat(code.getCode()).as(type.getSimpleName() + "." + constant.name()).isBetween(100000, 999999);
                assertThat(seen.add(code.getCode())).as("Duplicate error code: " + code.getCode()).isTrue();
            }
        }
    }

    @Test
    void everyEnumStaysInsideItsOwnDomain() {
        for (Map.Entry<Class<? extends Enum<?>>, Integer> entry : DOMAIN_TABLE.entrySet()) {
            int domain = entry.getValue();
            for (Enum<?> constant : entry.getKey().getEnumConstants()) {
                ErrorCode code = (ErrorCode) constant;
                assertThat(code.getCode() / 1000).as(entry.getKey().getSimpleName() + "." + constant.name()).isEqualTo(domain);
            }
        }
    }

    @Test
    void successCodeOccupiesOnlySequence000() {
        for (Class<? extends Enum<?>> type : DOMAIN_TABLE.keySet()) {
            for (Enum<?> constant : type.getEnumConstants()) {
                ErrorCode code = (ErrorCode) constant;
                if (code.getCode() % 1000 == 0) {
                    assertThat(constant).as("sequence 000 reserved for success: " + constant)
                            .isEqualTo(CommonErrorCodeEnum.COMMON_SUCCESS);
                }
            }
        }
    }

    @Test
    void messageKeyFollowsFourSegmentGrammar() {
        for (Class<? extends Enum<?>> type : DOMAIN_TABLE.keySet()) {
            for (Enum<?> constant : type.getEnumConstants()) {
                ErrorCode code = (ErrorCode) constant;
                assertThat(code.getLocaleKey()).as(constant.name()).startsWith("error.");
                assertThat(code.getMessage()).as(constant.name()).isEqualTo(code.getLocaleKey() + ".message");
                assertThat(code.getMessage().split("\\.")).as(constant.name()).hasSize(4);
            }
        }
    }

    @Test
    void everyErrorCodeHasBilingualMessage() {
        for (Class<? extends Enum<?>> type : DOMAIN_TABLE.keySet()) {
            for (Enum<?> constant : type.getEnumConstants()) {
                ErrorCode code = (ErrorCode) constant;
                if (code == CommonErrorCodeEnum.COMMON_SUCCESS) {
                    continue;
                }
                assertThat(ZH.getProperty(code.getMessage())).as("Missing zh message for " + constant).isNotBlank();
                assertThat(EN.getProperty(code.getMessage())).as("Missing en message for " + constant).isNotBlank();
            }
        }
    }

    @Test
    void bundleKeysMatchErrorCodeUnion() {
        Set<String> declared = new HashSet<>();
        for (Class<? extends Enum<?>> type : DOMAIN_TABLE.keySet()) {
            for (Enum<?> constant : type.getEnumConstants()) {
                ErrorCode code = (ErrorCode) constant;
                if (code != CommonErrorCodeEnum.COMMON_SUCCESS) {
                    declared.add(code.getMessage());
                }
            }
        }
        for (Properties bundle : List.of(ZH, EN)) {
            for (Object key : bundle.keySet()) {
                String name = String.valueOf(key);
                if (name.startsWith("error.")) {
                    assertThat(declared.contains(name)).as("Orphan error key without ErrorCode: " + name).isTrue();
                }
            }
        }
    }

    @Test
    void zhAndEnBundlesCarrySameKeys() {
        Map<String, String> zh = new HashMap<>();
        ZH.forEach((k, v) -> zh.put(String.valueOf(k), String.valueOf(v)));
        Map<String, String> en = new HashMap<>();
        EN.forEach((k, v) -> en.put(String.valueOf(k), String.valueOf(v)));
        assertThat(zh.keySet()).containsExactlyInAnyOrderElementsOf(en.keySet());
    }

    @Test
    void commonDomainCarriesTheFrozenCatalog() {
        Set<String> common = new HashSet<>();
        for (CommonErrorCodeEnum code : CommonErrorCodeEnum.values()) {
            common.add(code.name());
        }
        assertThat(common).containsExactlyInAnyOrder(
                "COMMON_SUCCESS", "COMMON_INTERNAL_ERROR", "COMMON_PARAM_INVALID", "COMMON_UNAUTHORIZED",
                "COMMON_SESSION_EXPIRED", "COMMON_LOGIN_FAILED", "COMMON_FORBIDDEN", "COMMON_NOT_FOUND",
                "COMMON_METHOD_NOT_ALLOWED", "COMMON_UNSUPPORTED_MEDIA_TYPE", "COMMON_TOO_MANY_REQUESTS",
                "COMMON_SERVICE_UNAVAILABLE", "COMMON_CONFLICT", "COMMON_UPSTREAM_INVALID");
        assertThat(CommonErrorCodeEnum.COMMON_SUCCESS.getCode()).isEqualTo(100000);
    }

    private static Properties loadBundle(String name) {
        Properties properties = new Properties();
        try (InputStream in = ErrorCodeContractTest.class.getClassLoader().getResourceAsStream(name)) {
            assertThat(in).as("Missing bundle: " + name).isNotNull();
            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                properties.load(reader);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read bundle: " + name, e);
        }
        return properties;
    }
}

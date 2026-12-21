package io.mockx.service.service;

import io.mockx.common.i18n.Option;
import io.mockx.common.error.ServiceException;
import io.mockx.service.exception.DictErrorCodeEnum;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;

import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import io.mockx.service.exception.ServerErrorCodeEnum;
import io.mockx.service.exception.WorkspaceErrorCodeEnum;
import io.mockx.service.service.DictService;

class DictServiceTest {

    private DictService service;

    @BeforeEach
    void setUp() {
        MessageSource messageSource = new ResourceBundleMessageSource() {{
            setBasename("messages");
            setDefaultEncoding("UTF-8");
            setFallbackToSystemLocale(false);
        }};
        service = new DictService(messageSource);
        LocaleContextHolder.setLocale(Locale.SIMPLIFIED_CHINESE);
    }

    @AfterEach
    void tearDown() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void protocolDictionaryCarriesTheContractValues() {
        List<Option> items = service.render("protocol").options();

        assertThat(items).extracting(Option::value).contains("HTTP", "WEBSOCKET");
        assertThat(items).allSatisfy(item -> assertThat(item.label()).isNotBlank());
    }

    @Test
    void labelsAreRenderedForTheRequestLocale() {
        LocaleContextHolder.setLocale(Locale.US);
        List<Option> items = service.render("audit_action").options();

        // V30（D2 批）：账户域动作 REGISTER/SETTINGS_UPDATE 追加在管理域 ADMIN_* 之后（枚举声明顺序）
        assertThat(items).extracting(Option::value).containsExactly("CREATE", "UPDATE", "START", "STOP", "RESTART",
                "DELETE", "ADMIN_TRANSFER_WORKSPACE", "ADMIN_UPSERT_ANNOUNCEMENT", "ADMIN_DELETE_ANNOUNCEMENT",
                "ADMIN_DELETE_WORKSPACE", "REGISTER", "SETTINGS_UPDATE");
        assertThat(items.get(0).label()).isEqualTo("Create");
        assertThat(items.get(6).label()).isEqualTo("Admin workspace transfer");
    }

    @Test
    void adminResourceTypesJoinTheDictDomain() {
        List<Option> items = service.render("audit_resource_type").options();

        // V30（D2 批）：+USER/SETTING（注册与系统设置资源）
        assertThat(items).extracting(Option::value).containsExactly("SERVER", "ENDPOINT", "SCENE", "WORKSPACE",
                "ANNOUNCEMENT", "USER", "SETTING");
    }

    @Test
    void unknownDictionaryIsRejected() {
        ServiceException exception = catchThrowableOfType(() -> service.render("not_a_domain"), ServiceException.class);

        assertThat(exception).isNotNull();
        assertThat(exception.getErrorCode()).isEqualTo(DictErrorCodeEnum.DICT_NOT_FOUND);
    }
}

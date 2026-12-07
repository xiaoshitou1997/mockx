package io.mockx.service.service;

import io.mockx.common.error.ServiceException;
import io.mockx.service.response.dict.DictItem;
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
        List<DictItem> items = service.values("protocol");

        assertThat(items).extracting(DictItem::getValue).contains("HTTP", "WEBSOCKET");
        assertThat(items).allSatisfy(item -> assertThat(item.getLabel()).isNotBlank());
    }

    @Test
    void labelsAreRenderedForTheRequestLocale() {
        LocaleContextHolder.setLocale(Locale.US);
        List<DictItem> items = service.values("audit_action");

        assertThat(items).extracting(DictItem::getValue).containsExactly("CREATE", "UPDATE", "START", "STOP", "RESTART", "DELETE");
        assertThat(items.get(0).getLabel()).isEqualTo("Create");
    }

    @Test
    void unknownDictionaryIsRejected() {
        ServiceException exception = catchThrowableOfType(() -> service.values("not_a_domain"), ServiceException.class);

        assertThat(exception).isNotNull();
        assertThat(exception.getErrorCode()).isEqualTo(DictErrorCodeEnum.DICT_NOT_FOUND);
    }
}

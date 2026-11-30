package io.mockx.controller;

import io.mockx.common.error.CommonErrorCodeEnum;
import io.mockx.common.web.Result;
import io.mockx.common.web.ResultAdvice;
import io.mockx.common.web.GlobalExceptionHandler;
import io.mockx.common.web.UnreadableBodyCodeResolver;
import io.mockx.dto.dict.DictItem;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.service.DictService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.MessageSource;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Collections;
import java.util.List;
import java.util.Locale;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DictControllerSliceTest {

    private MockMvc mvc;
    private DictService dictService;

    @BeforeEach
    void setUp() {
        dictService = mock(DictService.class);
        MessageSource messageSource = new ResourceBundleMessageSource() {{
            setBasename("messages");
            setDefaultEncoding("UTF-8");
            setFallbackToSystemLocale(false);
        }};
        Result.bindMessageSource(messageSource);

        @SuppressWarnings("unchecked")
        ObjectProvider<UnreadableBodyCodeResolver> resolvers = mock(ObjectProvider.class);
        when(resolvers.iterator()).thenReturn(Collections.emptyIterator());

        mvc = MockMvcBuilders.standaloneSetup(new DictController(dictService))
                .setControllerAdvice(new GlobalExceptionHandler(messageSource, resolvers),
                        new ResultAdvice(new MockEnvironment()
                                .withProperty("management.endpoints.web.base-path", "/actuator")))
                .build();
    }

    @AfterEach
    void tearDown() {
        org.springframework.context.i18n.LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void dictionaryReturnsValueAndLabelPairs() throws Exception {
        when(dictService.values("protocol")).thenReturn(List.of(
                new DictItem("HTTP", "HTTP"),
                new DictItem("WEBSOCKET", "WebSocket")));

        mvc.perform(get("/api/dicts/protocol").locale(Locale.SIMPLIFIED_CHINESE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(Result.SUCCESS_CODE))
                .andExpect(jsonPath("$.data[0].value").value("HTTP"))
                .andExpect(jsonPath("$.data[0].label").value("HTTP"))
                .andExpect(jsonPath("$.data[1].value").value("WEBSOCKET"));
    }

    @Test
    void unknownDictionaryMapsToItsErrorCode() throws Exception {
        when(dictService.values(any())).thenThrow(
                new io.mockx.common.error.ServiceException(MockxErrorCodeEnum.DICT_NOT_FOUND));

        mvc.perform(get("/api/dicts/not_a_domain").locale(Locale.SIMPLIFIED_CHINESE))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(MockxErrorCodeEnum.DICT_NOT_FOUND.code()));
    }

    @Test
    void accessDeniedUsesTheCommonForbiddenCode() throws Exception {
        org.springframework.security.access.AccessDeniedException denied =
                new org.springframework.security.access.AccessDeniedException("denied");
        when(dictService.values(any())).thenThrow(denied);

        mvc.perform(get("/api/dicts/protocol").locale(Locale.SIMPLIFIED_CHINESE))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(CommonErrorCodeEnum.COMMON_FORBIDDEN.code()));
    }
}

package io.mockx.controller;

import io.mockx.common.error.CommonErrorCodeEnum;
import io.mockx.common.web.GlobalExceptionHandler;
import io.mockx.common.web.UnreadableBodyCodeResolver;
import io.mockx.common.web.ParamErrorDetail;
import io.mockx.dto.user.CreateUserRequest;
import io.mockx.dto.user.UserView;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.security.UserPrincipal;
import io.mockx.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Web 层切片测试：只验证入口参数校验、错误码映射与统一包络形态，
 * 不重复 Service 已覆盖的业务逻辑（SKILL.md「测试」关键规则 2）。
 *
 * <p>用 {@code standaloneSetup} 装配 Controller + 真实 {@link GlobalExceptionHandler} +
 * 项目 <b>真实 messageSource（messages*.properties）</b> + Bean Validation，因此
 * 「约束 messageKey → 中英双语渲染」「校验失败 → COMMON_PARAM_INVALID + 字段明细进 data」
 * 「业务异常 → 业务错误码」三条链路都是被实际执行到的，而不是靠 mock 文案断言。</p>
 */
class UserControllerSliceTest {

    private MockMvc mvc;
    private UserService userService;
    private MessageSource messageSource;

    @BeforeEach
    void setUp() {
        userService = mock(UserService.class);
        messageSource = new ResourceBundleMessageSource() {{
            setBasename("messages");
            setDefaultEncoding("UTF-8");
            setFallbackToSystemLocale(false);
        }};

        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.setValidationMessageSource(messageSource);
        validator.afterPropertiesSet();

        @SuppressWarnings("unchecked")
        ObjectProvider<UnreadableBodyCodeResolver> resolvers = mock(ObjectProvider.class);
        when(resolvers.iterator()).thenReturn(Collections.emptyIterator());

        GlobalExceptionHandler handler = new GlobalExceptionHandler(messageSource, resolvers);
        mvc = MockMvcBuilders.standaloneSetup(new UserController(userService))
                .setControllerAdvice(handler)
                .setValidator(validator)
                .build();

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(new UserPrincipal(1L, "admin", "ADMIN"), null));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void blankUsernameIsRejectedWithFieldDetails() throws Exception {
        mvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"\",\"password\":\"secret123\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommonErrorCodeEnum.COMMON_PARAM_INVALID.code()))
                .andExpect(jsonPath("$.data[0].field").value("username"))
                .andExpect(jsonPath("$.data[0].message").isNotEmpty());

        verify(userService, never()).create(any());
    }

    @Test
    void shortPasswordIsRejected() throws Exception {
        mvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"bob\",\"password\":\"12345\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommonErrorCodeEnum.COMMON_PARAM_INVALID.code()))
                .andExpect(jsonPath("$.data[0].field").value("password"));

        verify(userService, never()).create(any());
    }

    @Test
    void validationMessagesAreLocalizedToEnglish() throws Exception {
        // 同一请求在 en-US 下必须给出英文文案（验证 messageKey 双语生效，而非仅中文兜底）
        mvc.perform(post("/api/users")
                        .header("Accept-Language", "en-US")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"\",\"password\":\"secret123\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data[0].message").value(org.hamcrest.Matchers.matchesPattern(".*[A-Za-z].*")))
                .andExpect(jsonPath("$.data[0].message").value(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.matchesPattern(".*[\\u4e00-\\u9fa5].*"))));
    }

    @Test
    void validPayloadReturnsEnvelopeWithOkCode() throws Exception {
        when(userService.create(any(CreateUserRequest.class)))
                .thenReturn(new UserView(7L, "bob", "Bob", "USER", "ENABLED", LocalDateTime.now(), null));

        mvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"bob\",\"password\":\"secret123\",\"name\":\"Bob\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.data.username").value("bob"));
    }

    @Test
    void unreadableBodyMapsToParamInvalid() throws Exception {
        mvc.perform(put("/api/users/7")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommonErrorCodeEnum.COMMON_PARAM_INVALID.code()));

        verify(userService, never()).update(eq(7L), any());
    }

    @Test
    void methodLevelParamConstraintMapsToParamInvalid() throws Exception {
        // @Validated 控制器上的 @RequestParam 约束失败抛 ConstraintViolationException，
        // 必须与请求体校验同包络（COMMON_PARAM_INVALID + 字段明细），不得落入 500 兜底。
        jakarta.validation.ConstraintViolation<?> violation =
                mock(jakarta.validation.ConstraintViolation.class);
        jakarta.validation.Path path = mock(jakarta.validation.Path.class);
        when(path.toString()).thenReturn("page.page");
        when(violation.getPropertyPath()).thenReturn(path);
        when(violation.getMessage()).thenReturn("页码不能小于 1");

        var response = new GlobalExceptionHandler(messageSource, emptyResolvers())
                .handleConstraintViolation(new jakarta.validation.ConstraintViolationException(Set.of(violation)));

        assertEquals(400, response.getStatusCode().value());
        assertEquals(CommonErrorCodeEnum.COMMON_PARAM_INVALID.code(), response.getBody().getCode());
        assertEquals("page.page", response.getBody().getData().get(0).getField());
    }

    private static ObjectProvider<UnreadableBodyCodeResolver> emptyResolvers() {
        ObjectProvider<UnreadableBodyCodeResolver> resolvers = mock(ObjectProvider.class);
        when(resolvers.iterator()).thenReturn(Collections.emptyIterator());
        return resolvers;
    }

    @Test
    void serviceBusinessFailureMapsToItsErrorCode() throws Exception {
        when(userService.create(any(CreateUserRequest.class)))
                .thenThrow(new io.mockx.common.error.ServiceException(MockxErrorCodeEnum.USERNAME_EXISTS));

        mvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"bob\",\"password\":\"secret123\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(MockxErrorCodeEnum.USERNAME_EXISTS.code()));
    }
}

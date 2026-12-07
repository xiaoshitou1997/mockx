package io.mockx.service.controller;

import io.mockx.service.response.user.CreateUserResponse;
import io.mockx.common.error.CommonErrorCodeEnum;
import io.mockx.common.web.Result;
import io.mockx.common.web.GlobalExceptionHandler;
import io.mockx.common.web.UnreadableBodyCodeResolver;
import io.mockx.service.request.user.CreateUserRequest;
import io.mockx.service.response.user.ListUserResponseItem;
import io.mockx.service.security.ApiKeyAuthenticationFilter;
import io.mockx.service.security.CsrfOriginGuardFilter;
import io.mockx.service.security.JwtAuthenticationFilter;
import io.mockx.service.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.Instant;
import java.util.Arrays;
import java.util.Arrays;
import java.util.Collections;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import io.mockx.service.exception.UserErrorCodeEnum;
import io.mockx.service.controller.UserController;

@WebMvcTest(value = UserController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE,
                classes = {ApiKeyAuthenticationFilter.class, JwtAuthenticationFilter.class,
                        CsrfOriginGuardFilter.class}))
@AutoConfigureMockMvc
@Import({GlobalExceptionHandler.class, io.mockx.common.i18n.I18nConfig.class, UserControllerSliceTest.SliceConfig.class})
class UserControllerSliceTest {

    private static final String USER_CREATE = "user:list:create";

    @MockitoBean
    private UserService userService;

    @org.springframework.beans.factory.annotation.Autowired
    private WebApplicationContext context;

    @TestConfiguration(proxyBeanMethods = false)
    @EnableMethodSecurity
    @EnableWebSecurity
    static class SliceConfig {

        @Bean
        SecurityFilterChain sliceFilterChain(HttpSecurity http) throws Exception {
            return http
                    .csrf(csrf -> csrf.disable())
                    .authorizeHttpRequests(requests -> requests.anyRequest().authenticated())
                    .build();
        }

        @Bean
        ObjectProvider<UnreadableBodyCodeResolver> emptyUnreadableBodyResolvers() {
            @SuppressWarnings("unchecked")
            ObjectProvider<UnreadableBodyCodeResolver> resolvers = mock(ObjectProvider.class);
            when(resolvers.iterator()).thenReturn(Collections.emptyIterator());
            return resolvers;
        }
    }

    @BeforeEach
    void pinDefaultLocale() {
        LocaleContextHolder.setLocale(java.util.Locale.SIMPLIFIED_CHINESE);
    }

    @AfterEach
    void tearDown() {
        LocaleContextHolder.resetLocaleContext();
    }

    private MockMvc mvc() {
        return MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
    }

    private static RequestPostProcessor withAuthorities(String... authorities) {
        return request -> {
            user("slice-user").authorities(Arrays.stream(authorities)
                    .map(SimpleGrantedAuthority::new)
                    .toArray(GrantedAuthority[]::new)).postProcessRequest(request);
            if (request.getHeader("Accept-Language") == null) {
                ((MockHttpServletRequest) request).addHeader("Accept-Language", "zh-CN");
            }
            return request;
        };
    }

    @Test
    void blankUsernameIsRejectedWithFieldDetails() throws Exception {
        mvc().perform(post("/api/users").with(withAuthorities(USER_CREATE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"\",\"password\":\"secret123\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommonErrorCodeEnum.COMMON_PARAM_INVALID.getCode()))
                .andExpect(jsonPath("$.data[0].field").value("username"))
                .andExpect(jsonPath("$.data[0].message").isNotEmpty());

        verify(userService, never()).create(any());
    }

    @Test
    void shortPasswordIsRejected() throws Exception {
        mvc().perform(post("/api/users").with(withAuthorities(USER_CREATE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"bob\",\"password\":\"12345\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommonErrorCodeEnum.COMMON_PARAM_INVALID.getCode()))
                .andExpect(jsonPath("$.data[0].field").value("password"));

        verify(userService, never()).create(any());
    }

    @Test
    void validationMessagesAreLocalizedToEnglish() throws Exception {
        mvc().perform(post("/api/users").with(withAuthorities(USER_CREATE))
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
                .thenReturn(new CreateUserResponse(new ListUserResponseItem(7L, "bob", "Bob", "USER", "ENABLED", Instant.now(), null)));

        mvc().perform(post("/api/users").with(withAuthorities(USER_CREATE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"bob\",\"password\":\"secret123\",\"name\":\"Bob\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(CommonErrorCodeEnum.COMMON_SUCCESS.getCode()))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.data.username").value("bob"));
    }

    @Test
    void unreadableBodyMapsToParamInvalid() throws Exception {
        mvc().perform(put("/api/users/7").with(withAuthorities(USER_CREATE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommonErrorCodeEnum.COMMON_PARAM_INVALID.getCode()));

        verify(userService, never()).update(eq(7L), any());
    }

    @Test
    void unknownStatusFilterIsRejectedByBinding() throws Exception {
        mvc().perform(get("/api/users").with(withAuthorities(USER_CREATE)).param("status", "NOT_A_STATUS"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommonErrorCodeEnum.COMMON_PARAM_INVALID.getCode()));

        verify(userService, never()).page(anyLong(), anyLong(), any(), any());
    }

    @Test
    void oversizedPageSizeIsRejectedByBinding() throws Exception {
        mvc().perform(get("/api/users").with(withAuthorities(USER_CREATE)).param("size", "1000"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommonErrorCodeEnum.COMMON_PARAM_INVALID.getCode()))
                .andExpect(jsonPath("$.data[0].field").value("size"));

        verify(userService, never()).page(anyLong(), anyLong(), any(), any());
    }

    @Test
    void methodLevelParamConstraintMapsToParamInvalid() throws Exception {
        jakarta.validation.ConstraintViolation<?> violation =
                mock(jakarta.validation.ConstraintViolation.class);
        jakarta.validation.Path path = mock(jakarta.validation.Path.class);
        when(path.toString()).thenReturn("page.page");
        when(violation.getPropertyPath()).thenReturn(path);
        when(violation.getMessage()).thenReturn("页码不能小于 1");

        StaticMessageSource messageSource = new StaticMessageSource();
        messageSource.addMessage(CommonErrorCodeEnum.COMMON_PARAM_INVALID.getMessage(),
                java.util.Locale.SIMPLIFIED_CHINESE, "参数校验失败");
        var servletResponse = new org.springframework.mock.web.MockHttpServletResponse();
        var body = new GlobalExceptionHandler(messageSource, emptyResolvers())
                .handleConstraintViolation(servletResponse, new jakarta.validation.ConstraintViolationException(Set.of(violation)));

        assertThat(servletResponse.getStatus()).isEqualTo(400);
        assertThat(body.code()).isEqualTo(CommonErrorCodeEnum.COMMON_PARAM_INVALID.getCode());
        assertThat(body.data().get(0).field()).isEqualTo("page.page");
    }

    private static ObjectProvider<UnreadableBodyCodeResolver> emptyResolvers() {
        @SuppressWarnings("unchecked")
        ObjectProvider<UnreadableBodyCodeResolver> resolvers = mock(ObjectProvider.class);
        when(resolvers.iterator()).thenReturn(Collections.emptyIterator());
        return resolvers;
    }

    @Test
    void serviceBusinessFailureMapsToItsErrorCode() throws Exception {
        when(userService.create(any(CreateUserRequest.class)))
                .thenThrow(new io.mockx.common.error.ServiceException(UserErrorCodeEnum.USERNAME_EXISTS));

        mvc().perform(post("/api/users").with(withAuthorities(USER_CREATE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"bob\",\"password\":\"secret123\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(UserErrorCodeEnum.USERNAME_EXISTS.getCode()));
    }

    @Test
    void missingAuthorityIsRejectedWithTheCommonForbiddenCode() throws Exception {
        mvc().perform(post("/api/users").with(withAuthorities("user:list"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"bob\",\"password\":\"secret123\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(CommonErrorCodeEnum.COMMON_FORBIDDEN.getCode()));

        verify(userService, never()).create(any());
    }

    @Test
    void envelopeAlwaysCarriesCodeMessageAndData() throws Exception {
        var response = mvc().perform(post("/api/users").with(withAuthorities(USER_CREATE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"bob\",\"password\":\"secret123\"}"))
                .andReturn().getResponse();

        assertThat(response.getContentType()).contains("application/json");
        assertThat(response.getContentAsString()).contains("\"code\"", "\"message\"", "\"data\"");
    }

    @org.springframework.beans.factory.annotation.Autowired
    private MockMvc mvc;
}

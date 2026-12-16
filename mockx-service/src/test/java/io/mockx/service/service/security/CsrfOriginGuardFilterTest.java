package io.mockx.service.service.security;

import tools.jackson.databind.json.JsonMapper;
import io.mockx.common.error.CommonErrorCodeEnum;
import io.mockx.common.web.Result;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import io.mockx.service.service.security.CsrfOriginGuardFilter;

class CsrfOriginGuardFilterTest {

    private CsrfOriginGuardFilter filter;
    private FilterChain chain;

    @BeforeEach
    void setUp() {
        StaticMessageSource messageSource = new StaticMessageSource();
        for (CommonErrorCodeEnum code : CommonErrorCodeEnum.values()) {
            messageSource.addMessage(code.getMessage(), Locale.SIMPLIFIED_CHINESE, code.name());
        }
        filter = new CsrfOriginGuardFilter(new org.springframework.context.support.MessageSourceAccessor(messageSource), JsonMapper.builder().build());
        chain = mock(FilterChain.class);
    }

    @Test
    void safeMethodPassesThroughEvenWithForeignOrigin() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/servers");
        request.addHeader("Origin", "https://evil.example");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    void missingOriginPassesThrough() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/servers");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
    }

    @Test
    void sameOriginPassesThrough() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/servers");
        request.addHeader("Origin", "http://127.0.0.1:9878");
        request.addHeader("Host", "127.0.0.1:9878");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
    }

    @Test
    void sameOriginWithoutPortPassesThrough() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("PUT", "/api/servers/1");
        request.addHeader("Origin", "http://127.0.0.1");
        request.addHeader("Host", "127.0.0.1");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
    }

    @Test
    void foreignOriginRejectedOnUnsafeMethod() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("DELETE", "/api/servers/1");
        request.addHeader("Origin", "https://evil.example");
        request.addHeader("Host", "127.0.0.1:9878");
        request.setPreferredLocales(java.util.List.of(Locale.SIMPLIFIED_CHINESE));
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        verify(chain, never()).doFilter(request, response);
        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentType()).startsWith("application/json");
        assertThat(response.getContentAsString()).contains(String.valueOf(CommonErrorCodeEnum.COMMON_FORBIDDEN.getCode()));
    }

    @Test
    void malformedOriginRejectedOnUnsafeMethod() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("PATCH", "/api/servers/1");
        request.addHeader("Origin", "not a uri");
        request.addHeader("Host", "127.0.0.1:9878");
        request.setPreferredLocales(java.util.List.of(Locale.SIMPLIFIED_CHINESE));
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        verify(chain, never()).doFilter(request, response);
        assertThat(response.getStatus()).isEqualTo(403);
    }

    @Test
    void originWithoutHostRejectedOnUnsafeMethod() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/servers");
        request.addHeader("Origin", "null");
        request.addHeader("Host", "127.0.0.1:9878");
        request.setPreferredLocales(java.util.List.of(Locale.SIMPLIFIED_CHINESE));
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        verify(chain, never()).doFilter(request, response);
        assertThat(response.getStatus()).isEqualTo(403);
    }

    @Test
    void blankOriginPassesThrough() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/servers");
        request.addHeader("Origin", "   ");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
    }
}

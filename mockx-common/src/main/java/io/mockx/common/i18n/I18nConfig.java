package io.mockx.common.i18n;

import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.i18n.AcceptHeaderLocaleResolver;

import java.util.List;

/**
 * 国际化装配：语言资源按 {@code messages*.properties} 载体（properties 文件由可运行服务模块持有，
 * 库模块不携带）；请求语言按 {@code Accept-Language} 解析，失败回落 zh-CN；
 * Bean Validation 约束提示走同一 MessageSource，按请求 locale 解析。
 */
@Configuration
public class I18nConfig {

    @Bean
    public MessageSource messageSource() {
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasenames("messages");
        source.setDefaultEncoding("UTF-8");
        source.setDefaultLocale(java.util.Locale.SIMPLIFIED_CHINESE);
        return source;
    }

    @Bean
    public LocaleResolver localeResolver() {
        AcceptHeaderLocaleResolver resolver = new AcceptHeaderLocaleResolver();
        resolver.setSupportedLocales(List.of(java.util.Locale.SIMPLIFIED_CHINESE, java.util.Locale.US));
        resolver.setDefaultLocale(java.util.Locale.SIMPLIFIED_CHINESE);
        return resolver;
    }

    /** Bean Validation 走 Spring MessageSource：约束提示按请求 locale 从 messages*.properties 解析，不在注解硬编码文案。 */
    @Bean
    public LocalValidatorFactoryBean validator(MessageSource messageSource) {
        LocalValidatorFactoryBean bean = new LocalValidatorFactoryBean();
        bean.setValidationMessageSource(messageSource);
        return bean;
    }
}

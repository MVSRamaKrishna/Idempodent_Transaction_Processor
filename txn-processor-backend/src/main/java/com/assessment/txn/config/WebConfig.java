package com.assessment.txn.config;

import com.assessment.txn.apiserver.AdminAuthInterceptor;
import com.assessment.txn.apiserver.BodyLimitFilter;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final AdminToken adminToken;
    private final TxnProperties props;

    public WebConfig(AdminToken adminToken, TxnProperties props) {
        this.adminToken = adminToken;
        this.props = props;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new AdminAuthInterceptor(adminToken)).addPathPatterns("/admin/**");
    }

    @Bean
    public FilterRegistrationBean<BodyLimitFilter> bodyLimitFilter() {
        FilterRegistrationBean<BodyLimitFilter> reg = new FilterRegistrationBean<>(new BodyLimitFilter(props.maxBodyBytes()));
        reg.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return reg;
    }
}

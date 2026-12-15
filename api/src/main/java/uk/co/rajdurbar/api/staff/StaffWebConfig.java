package uk.co.rajdurbar.api.staff;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Every staff endpoint needs a session, except signing in and out. */
@Configuration(proxyBeanMethods = false)
class StaffWebConfig implements WebMvcConfigurer {

    private final StaffSessions sessions;

    StaffWebConfig(StaffSessions sessions) {
        this.sessions = sessions;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new StaffAuthInterceptor(sessions))
                .addPathPatterns("/api/staff", "/api/staff/**")
                .excludePathPatterns(StaffAuthController.LOGIN, StaffAuthController.LOGOUT);
    }
}

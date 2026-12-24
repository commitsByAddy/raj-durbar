package uk.co.rajdurbar.api.staff;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Every staff endpoint needs a session, except signing in and out. Some need the Admin login. */
@Configuration(proxyBeanMethods = false)
class StaffWebConfig implements WebMvcConfigurer {

    private final StaffSessions sessions;

    StaffWebConfig(StaffSessions sessions) {
        this.sessions = sessions;
    }

    /** Only the Admin login may use these. The order of registration is the order of the checks. */
    static final String[] ADMIN_PATHS = {
        "/api/staff/menu-sections", "/api/staff/menu-sections/**", "/api/staff/menu-sections:*",
        "/api/staff/menu-items", "/api/staff/menu-items/**", "/api/staff/menu-items:*",
        "/api/staff/opening-hours", "/api/staff/opening-hours/**",
        "/api/staff/special-hours", "/api/staff/special-hours/**",
        "/api/staff/offers", "/api/staff/offers/**", "/api/staff/offers:*",
        "/api/staff/staff-password", "/api/staff/staff-password/**",
        "/api/staff/activity", "/api/staff/activity/**",
    };

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new StaffAuthInterceptor(sessions))
                .addPathPatterns("/api/staff", "/api/staff/**")
                .excludePathPatterns(StaffAuthController.LOGIN, StaffAuthController.LOGOUT);
        registry.addInterceptor(new AdminOnlyInterceptor()).addPathPatterns(ADMIN_PATHS);
    }
}

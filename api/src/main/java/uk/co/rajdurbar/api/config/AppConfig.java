package uk.co.rajdurbar.api.config;

import java.time.Clock;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AppProperties.class)
public class AppConfig {

    /** Restaurant-local clock; tests replace it with a fixed one. */
    @Bean
    Clock clock(AppProperties props) {
        return Clock.system(props.timeZone());
    }
}

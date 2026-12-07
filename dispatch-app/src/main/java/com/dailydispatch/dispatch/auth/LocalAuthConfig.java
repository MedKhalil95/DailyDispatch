package com.dailydispatch.dispatch.auth;

import com.dailydispatch.dispatch.config.DispatchProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
@ConditionalOnProperty(prefix = "dispatch.auth", name = "mode", havingValue = "local")
public class LocalAuthConfig {

    @Bean
    PasswordEncoder localPasswordEncoder(DispatchProperties props) {
        return new BCryptPasswordEncoder(props.auth().local().bcryptStrength());
    }
}

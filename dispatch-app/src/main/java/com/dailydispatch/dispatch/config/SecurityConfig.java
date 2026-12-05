package com.dailydispatch.dispatch.config;

import com.dailydispatch.dispatch.auth.AuthServiceAuthenticationProvider;
import jakarta.servlet.DispatcherType;
import org.springframework.boot.actuate.autoconfigure.security.servlet.EndpointRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.util.matcher.RequestMatcher;

/**
 * Who may do what. Roles come from auth-service ("manager", "employee",
 * "delegation") and become ROLE_MANAGER / ROLE_EMPLOYEE / ROLE_DELEGATION.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http,
                                    AuthServiceAuthenticationProvider authProvider,
                                    EmployeeLogoutHandler logoutHandler) throws Exception {

        // The browser JS reads the XSRF-TOKEN cookie and echoes it in X-XSRF-TOKEN.
        CookieCsrfTokenRepository csrfRepo = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrfRepo.setCookieCustomizer(cookie -> cookie.sameSite("Lax"));

        RequestMatcher apiRequest = request -> request.getRequestURI().startsWith("/api/");
        RequestMatcher logoutRequest = request -> "/logout".equals(request.getRequestURI());

        AuthenticationFailureHandler loginFailure = (request, response, exception) -> {
            String code = exception instanceof LockedException ? "locked"
                    : exception instanceof AuthenticationServiceException ? "unavailable"
                    : "invalid";
            response.sendRedirect("/login?error=" + code);
        };

        http
                .authenticationProvider(authProvider)
                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfRepo)
                        .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler())
                        // Socket.IO polling POSTs can't carry our header; they only deliver protocol packets.
                        .ignoringRequestMatchers("/socket.io/**"))
                .addFilterAfter(new CsrfCookieFilter(), BasicAuthenticationFilter.class)
                .authorizeHttpRequests(auth -> auth
                        // JSP views are rendered via an internal FORWARD (and errors via ERROR); the original
                        // request was already authorized, so don't re-check these internal dispatches.
                        .dispatcherTypeMatchers(DispatcherType.FORWARD, DispatcherType.ERROR).permitAll()
                        .requestMatchers(EndpointRequest.to("health")).permitAll()
                        .requestMatchers("/login", "/error", "/static/**").permitAll()
                        .requestMatchers("/manager", "/api/geocode").hasRole("MANAGER")
                        .requestMatchers("/employee", "/api/my-location").hasRole("EMPLOYEE")
                        .requestMatchers("/delegation").hasRole("DELEGATION")
                        .requestMatchers("/api/employee-locations").hasAnyRole("MANAGER", "DELEGATION")
                        .requestMatchers(HttpMethod.POST, "/api/tasks", "/api/locations").hasRole("MANAGER")
                        .requestMatchers(HttpMethod.DELETE, "/api/tasks/**").hasRole("MANAGER")
                        .requestMatchers(HttpMethod.PATCH, "/api/tasks/**").hasAnyRole("MANAGER", "EMPLOYEE")
                        // everything else (pages' shared APIs, /socket.io/**) just needs a signed-in user
                        .anyRequest().authenticated())
                .formLogin(form -> form
                        .loginPage("/login")
                        .loginProcessingUrl("/login")
                        .usernameParameter("username")
                        .passwordParameter("password")
                        .defaultSuccessUrl("/", true)
                        .failureHandler(loginFailure)
                        .permitAll())
                .logout(logout -> logout
                        // GET on purpose: the existing "Sign out" link is a plain <a href="/logout">.
                        .logoutRequestMatcher(logoutRequest)
                        .addLogoutHandler(logoutHandler)
                        .logoutSuccessUrl("/login")
                        .invalidateHttpSession(true))
                .exceptionHandling(ex -> ex
                        // fetch() callers get a 401 they can act on instead of an HTML redirect.
                        .defaultAuthenticationEntryPointFor(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED), apiRequest));

        return http.build();
    }
}

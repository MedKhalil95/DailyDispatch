package com.dailydispatch.dispatch.config;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class HttpClientsConfig {

    private static SimpleClientHttpRequestFactory factory(Duration connect, Duration read) {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout((int) connect.toMillis());
        f.setReadTimeout((int) read.toMillis());
        return f;
    }

    @Bean
    @Qualifier("authClient")
    RestClient authRestClient(DispatchProperties props) {
        DispatchProperties.Auth a = props.auth();
        RestClient.Builder b = RestClient.builder()
                .baseUrl(a.baseUrl())
                .requestFactory(factory(a.connectTimeout(), a.readTimeout()));
        if (a.serviceToken() != null && !a.serviceToken().isBlank()) {
            b.defaultHeader("X-Service-Token", a.serviceToken());
        }
        return b.build();
    }

    @Bean
    @Qualifier("geocodingClient")
    RestClient geocodingRestClient(DispatchProperties props) {
        DispatchProperties.Geocoding g = props.geocoding();
        return RestClient.builder()
                .baseUrl(g.baseUrl())
                .requestFactory(factory(g.timeout(), g.timeout()))
                // Nominatim's usage policy requires an identifying User-Agent.
                .defaultHeader("User-Agent", g.userAgent())
                .build();
    }
}

package web.config;

import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import web.service.WebAccountsService;

import java.time.Duration;

/**
 * Configuration for the web service's interaction with other microservices.
 * This class demonstrates how to configure service discovery and client-side load balancing.
 *
 * @author Paul Chapman
 */
@Configuration
public class WebServerConfiguration {
    /**
     * URL uses the logical name of account-service - upper or lower case,
     * doesn't matter.
     *
     * This is NOT a real URL! The string "ACCOUNTS-SERVICE" is a
     * logical service name registered with Eureka. When a client built from the
     * {@code @LoadBalanced} builder makes a request, Spring Cloud will:
     * 1. Query Eureka for instances of "ACCOUNTS-SERVICE"
     * 2. Select an available instance (load balancing)
     * 3. Replace "ACCOUNTS-SERVICE" with the actual URL (e.g., "http://localhost:3333")
     *
     * This enables dynamic service discovery without hardcoding URLs.
     */
    private static final String ACCOUNTS_SERVICE_URL = "http://ACCOUNTS-SERVICE";

    /**
     * The AccountService encapsulates the interaction with the micro-service.
     *
     * @param restClientBuilder The load-balanced builder declared below.
     * @return A new service instance.
     */
    @Bean
    public WebAccountsService accountsService(RestClient.Builder restClientBuilder) {
        return new WebAccountsService(restClientBuilder.baseUrl(ACCOUNTS_SERVICE_URL).build());
    }

    /**
     * Creates a RestClient builder with client-side load balancing enabled.
     *
     * The @LoadBalanced annotation is crucial for microservices:
     * - It enables Eureka service discovery: every RestClient built from this builder
     *   asks Eureka for the instances of a service name (e.g., "ACCOUNTS-SERVICE")
     * - It enables client-side load balancing: When multiple instances exist, requests
     *   are distributed across them (round-robin by default)
     * - It does not retry: if the chosen instance is dead, that request fails
     *   until Eureka and the client cache stop offering it
     *
     * Without @LoadBalanced, the client would treat "ACCOUNTS-SERVICE" as a literal
     * hostname and fail to connect.
     *
     * @return A RestClient builder configured for service discovery and load balancing
     */
    @LoadBalanced
    @Bean
    public RestClient.Builder restClientBuilder() {
        // Without a connect timeout, a call to a dead instance can hang for
        // more than a minute on some machines instead of failing at once.
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(2));
        return RestClient.builder().requestFactory(requestFactory);
    }
}

package web.service;

import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import web.model.Account;

import java.util.Arrays;
import java.util.List;
import java.util.logging.Logger;

/**
 * Service layer that encapsulates communication with the Accounts microservice.
 *
 * This class demonstrates service-to-service communication in
 * microservices architecture:
 * - Uses a RestClient (built from a @LoadBalanced builder) to make HTTP calls
 * - Service discovery: The base URL contains a logical name (e.g., "ACCOUNTS-SERVICE")
 *   that Eureka resolves to actual instance URLs
 * - Load balancing: When multiple instances exist, requests are automatically
 *   distributed across them
 *
 * This pattern hides the complexity of service discovery from the controller layer.
 *
 * @author Paul Chapman
 */
public class WebAccountsService {

    private final RestClient restClient;

    private final Logger logger = Logger.getLogger(WebAccountsService.class
            .getName());

    public WebAccountsService(RestClient restClient) {
        this.restClient = restClient;
    }

    /**
     * Finds an account by account number by calling the Accounts microservice.
     *
     * This method demonstrates service-to-service communication:
     * - The base URL (e.g., "http://ACCOUNTS-SERVICE") is resolved by Eureka
     * - The load-balanced RestClient handles service discovery and load balancing
     * - If the Accounts service is unavailable, this will throw an exception
     *   (consider implementing a circuit breaker for production)
     *
     * @param accountNumber The 9-digit account number
     * @return The account if found
     */
    public Account findByNumber(String accountNumber) {
        logger.info("findByNumber() invoked: for " + accountNumber);
        return restClient.get()
                .uri("/accounts/{number}", accountNumber)
                .retrieve()
                .body(Account.class);
    }

    /**
     * Finds accounts by owner name (partial match) by calling the Accounts microservice.
     *
     * This method shows error handling in microservices:
     * - Catches HttpClientErrorException (404) when no accounts are found
     * - Returns null instead of throwing, allowing graceful handling
     * - Demonstrates that service failures need to be handled explicitly
     *
     * @param name Partial owner name to search for
     * @return List of matching accounts, or null if none found
     */
    public List<Account> byOwnerContains(String name) {
        logger.info("byOwnerContains() invoked:  for " + name);
        Account[] accounts = null;

        try {
            accounts = restClient.get()
                    .uri("/accounts/owner/{name}", name)
                    .retrieve()
                    .body(Account[].class);
        } catch (HttpClientErrorException e) { // 404
            // Nothing found
        }

        if (accounts == null || accounts.length == 0) {
            return null;
        } else {
            return Arrays.asList(accounts);
        }
    }
}

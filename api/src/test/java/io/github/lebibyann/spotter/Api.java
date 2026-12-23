package io.github.lebibyann.spotter;

import io.github.lebibyann.spotter.shared.security.Role;
import io.github.lebibyann.spotter.shared.security.TokenIssuer;
import java.time.ZoneId;
import java.util.UUID;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.web.client.RestClient;

/**
 * An HTTP client for the running API. {@link #anonymous()} sends no token; {@link #as(UUID, Role)}
 * signs one for any user, so a test can play two coaches against each other (R1).
 */
@TestComponent
public class Api {

	/** The zone in which the API counts days (D44). A test that plans by date takes today in it. */
	public static final ZoneId ZONE = ZoneId.of("Europe/Paris");

	private final WebServerApplicationContext context;
	private final TokenIssuer tokens;

	Api(WebServerApplicationContext context, TokenIssuer tokens) {
		this.context = context;
		this.tokens = tokens;
	}

	public RestClient anonymous() {
		return builder().build();
	}

	public RestClient as(UUID userId, Role role) {
		return withToken(tokens.issue(userId, role));
	}

	public RestClient withToken(String token) {
		return builder().defaultHeader("Authorization", "Bearer " + token).build();
	}

	private RestClient.Builder builder() {
		return RestClient.builder()
			.baseUrl("http://localhost:" + context.getWebServer().getPort())
			// Tests assert on error statuses, so a 4xx is a value, not an exception.
			.defaultStatusHandler(status -> true, (request, response) -> { });
	}

}

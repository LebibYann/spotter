package io.github.lebibyann.spotter.shared;

import static org.assertj.core.api.Assertions.assertThat;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import io.github.lebibyann.spotter.Api;
import io.github.lebibyann.spotter.IntegrationTest;
import io.github.lebibyann.spotter.shared.security.Role;
import io.github.lebibyann.spotter.shared.security.TokenIssuer;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import tools.jackson.databind.JsonNode;

@IntegrationTest
class SecurityTests {

	private static final UUID COACH = UUID.fromString("00000000-0000-0000-0000-00000000c0ac");

	@Autowired
	private Api api;

	@Autowired
	private JwtEncoder encoder;

	@Autowired
	private JwtDecoder jwts;

	@Test
	void aSignedTokenIdentifiesTheCaller() {
		// /me reads the account, so the caller signs up first.
		var signedUp = api.anonymous().post().uri("/api/v1/auth/coaches")
			.body(Map.of("email", "coach-" + UUID.randomUUID() + "@example.test",
				"password", "correct horse battery", "name", "Jordan Vale"))
			.retrieve().body(JsonNode.class);
		var id = jwts.decode(signedUp.get("token").asString()).getSubject();

		var response = api.as(UUID.fromString(id), Role.COACH).get().uri("/api/v1/me").retrieve()
			.toEntity(String.class);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody()).contains(id).contains("\"COACH\"");
	}

	@Test
	void aRouteRefusesACallerWithoutAToken() {
		var response = api.anonymous().get().uri("/api/v1/me").retrieve().toBodilessEntity();

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
	}

	@Test
	void aRouteRefusesAnExpiredToken() {
		var anHourAgo = Clock.fixed(Instant.now().minus(Duration.ofHours(1)), ZoneOffset.UTC);
		var expired = new TokenIssuer(encoder, Duration.ofMinutes(15), anHourAgo).issue(COACH, Role.COACH);

		var response = api.withToken(expired).get().uri("/api/v1/me").retrieve().toBodilessEntity();

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
	}

	@Test
	void aRouteRefusesATokenSignedWithAnotherKey() {
		var otherKey = new SecretKeySpec(
			"another-secret-that-is-long-enough-0123456789".getBytes(StandardCharsets.UTF_8), "HmacSHA256");
		var forged = new TokenIssuer(new NimbusJwtEncoder(new ImmutableSecret<>(otherKey)), Duration.ofMinutes(15),
			Clock.systemUTC()).issue(COACH, Role.ADMIN);

		var response = api.withToken(forged).get().uri("/api/v1/me").retrieve().toBodilessEntity();

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
	}

	@Test
	void anUnknownRouteAnswersProblemDetails() {
		var response = api.as(COACH, Role.COACH).get().uri("/api/v1/nothing-here").retrieve().toEntity(String.class);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
	}

}

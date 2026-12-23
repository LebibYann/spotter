package io.github.lebibyann.spotter.identity;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.lebibyann.spotter.Api;
import io.github.lebibyann.spotter.IntegrationTest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import tools.jackson.databind.JsonNode;

/** A rotating refresh token keeps a user signed in (D43). */
@IntegrationTest
class RefreshTokenTests {

	private static final String PASSWORD = "correct horse battery";
	private static final Pattern COOKIE_VALUE = Pattern.compile("^spotter_refresh=([^;]*)");

	@Autowired
	private Api api;

	@Autowired
	private JwtDecoder jwts;

	@Autowired
	private JdbcTemplate jdbc;

	@Test
	void signingInSetsAnHttpOnlyStrictCookieLimitedToTheAuthPath() {
		var response = signUp();

		var cookie = response.getHeaders().getFirst(HttpHeaders.SET_COOKIE);
		assertThat(cookie).startsWith("spotter_refresh=").contains("; Path=/api/v1/auth", "; HttpOnly", "; Secure",
				"; SameSite=Strict", "; Max-Age=1209600");
		assertThat(value(response)).hasSizeGreaterThanOrEqualTo(43);
	}

	@Test
	void signingInWithAPasswordSetsTheCookieToo() {
		var email = uniqueEmail();
		signUp(email);

		var response = api.anonymous().post().uri("/api/v1/auth/sign-in")
			.body(Map.of("email", email, "password", PASSWORD)).retrieve().toEntity(JsonNode.class);

		assertThat(refresh(value(response)).getStatusCode()).isEqualTo(HttpStatus.OK);
	}

	@Test
	void aRefreshGivesANewAccessTokenForTheSameAccountAndRotatesTheCookie() {
		var signedUp = signUp();
		var account = subject(signedUp);
		var first = value(signedUp);

		var response = refresh(first);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(subject(response)).isEqualTo(account);
		assertThat(response.getBody().get("demo").asBoolean()).isFalse();
		var second = value(response);
		assertThat(second).isNotEqualTo(first);
		var me = api.withToken(response.getBody().get("token").asString()).get().uri("/api/v1/me").retrieve()
			.toEntity(String.class);
		assertThat(me.getBody()).contains(account);
		assertThat(refresh(second).getStatusCode()).isEqualTo(HttpStatus.OK);
	}

	@Test
	void onlyTheHashOfARefreshTokenIsStored() {
		var token = value(signUp());

		assertThat(jdbc.queryForObject("select count(*) from refresh_token where hash = ?", Integer.class,
				(Object) sha256(token))).isEqualTo(1);
		assertThat(jdbc.queryForObject("select count(*) from refresh_token where encode(hash, 'escape') like ?",
				Integer.class, "%" + token + "%")).isZero();
	}

	@Test
	void twoTabsRefreshingWithTheSameCookieAtOnceBothStaySignedIn() {
		var shared = value(signUp());

		var firstTab = refresh(shared);
		var secondTab = refresh(shared);

		assertThat(firstTab.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(secondTab.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(refresh(value(firstTab)).getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(refresh(value(secondTab)).getStatusCode()).isEqualTo(HttpStatus.OK);
	}

	@Test
	void reusingARotatedTokenAfterTheGraceWindowRevokesTheWholeFamily() {
		var old = value(signUp());
		var current = value(refresh(old));
		rotatedLongAgo(old);

		var replay = refresh(old);

		assertThat(replay.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
		assertThat(replay.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(refresh(current).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
	}

	@Test
	void aReuseRevokesOnlyItsOwnFamily() {
		var email = uniqueEmail();
		var thisDevice = value(signUp(email));
		var otherDevice = value(signIn(email));
		refresh(thisDevice);
		rotatedLongAgo(thisDevice);

		refresh(thisDevice);

		assertThat(refresh(otherDevice).getStatusCode()).isEqualTo(HttpStatus.OK);
	}

	@Test
	void signingOutRevokesTheFamilyAndClearsTheCookie() {
		var old = value(signUp());
		var current = value(refresh(old));

		var response = api.anonymous().post().uri("/api/v1/auth/sign-out").header(HttpHeaders.COOKIE,
				"spotter_refresh=" + current).retrieve().toBodilessEntity();

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
		assertThat(response.getHeaders().getFirst(HttpHeaders.SET_COOKIE)).startsWith("spotter_refresh=;")
			.contains("; Path=/api/v1/auth", "; Max-Age=0");
		assertThat(refresh(current).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
		// Within the grace window, but the family is revoked.
		assertThat(refresh(old).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
	}

	@Test
	void signingOutWithoutACookieStillSucceeds() {
		var response = api.anonymous().post().uri("/api/v1/auth/sign-out").retrieve().toBodilessEntity();

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
	}

	@Test
	void anExpiredRefreshTokenIsRefused() {
		var token = value(signUp());
		jdbc.update("update refresh_token set expires_at = now() - interval '1 second' where hash = ?",
				(Object) sha256(token));

		assertThat(refresh(token).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
	}

	@Test
	void aMissingOrUnknownCookieIsRefusedAndCleared() {
		var missing = api.anonymous().post().uri("/api/v1/auth/refresh").retrieve().toEntity(String.class);
		var unknown = refresh("not-a-token");

		assertThat(missing.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
		assertThat(missing.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(unknown.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
		assertThat(unknown.getHeaders().getFirst(HttpHeaders.SET_COOKIE)).contains("Max-Age=0");
	}

	@Test
	void aRefreshIgnoresAStaleBearerToken() {
		var token = value(signUp());

		var response = api.withToken("not-a-jwt").post().uri("/api/v1/auth/refresh")
			.header(HttpHeaders.COOKIE, "spotter_refresh=" + token).retrieve().toEntity(JsonNode.class);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
	}

	private void rotatedLongAgo(String token) {
		jdbc.update("update refresh_token set rotated_at = rotated_at - interval '1 hour' where hash = ?",
				(Object) sha256(token));
	}

	private ResponseEntity<JsonNode> refresh(String token) {
		return api.anonymous().post().uri("/api/v1/auth/refresh").header(HttpHeaders.COOKIE, "spotter_refresh=" + token)
			.retrieve().toEntity(JsonNode.class);
	}

	private ResponseEntity<JsonNode> signUp() {
		return signUp(uniqueEmail());
	}

	private ResponseEntity<JsonNode> signUp(String email) {
		var response = api.anonymous().post().uri("/api/v1/auth/athletes")
			.body(Map.of("email", email, "password", PASSWORD, "name", "Robin Hale")).retrieve().toEntity(JsonNode.class);
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		return response;
	}

	private ResponseEntity<JsonNode> signIn(String email) {
		var response = api.anonymous().post().uri("/api/v1/auth/sign-in")
			.body(Map.of("email", email, "password", PASSWORD)).retrieve().toEntity(JsonNode.class);
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		return response;
	}

	private String subject(ResponseEntity<JsonNode> response) {
		return jwts.decode(response.getBody().get("token").asString()).getSubject();
	}

	private static String value(ResponseEntity<?> response) {
		var cookie = response.getHeaders().getFirst(HttpHeaders.SET_COOKIE);
		assertThat(cookie).as("Set-Cookie").isNotNull();
		var matcher = COOKIE_VALUE.matcher(cookie);
		assertThat(matcher.find()).as(cookie).isTrue();
		return matcher.group(1);
	}

	private static byte[] sha256(String token) {
		try {
			return MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII));
		}
		catch (NoSuchAlgorithmException impossible) {
			throw new IllegalStateException(impossible);
		}
	}

	private static String uniqueEmail() {
		return "athlete-" + UUID.randomUUID() + "@example.test";
	}

}

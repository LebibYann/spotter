package io.github.lebibyann.spotter.identity;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.lebibyann.spotter.Api;
import io.github.lebibyann.spotter.IntegrationTest;
import io.github.lebibyann.spotter.shared.security.Role;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import tools.jackson.databind.JsonNode;

/** An athlete signs up alone, with no invitation and no coach (D28). */
@IntegrationTest
class AthleteSignUpTests {

	private static final String PASSWORD = "correct horse battery";

	@Autowired
	private Api api;

	@Autowired
	private JwtDecoder jwts;

	@Autowired
	private Accounts accounts;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private PasswordEncoder passwords;

	@Test
	void aNewAthleteGetsATokenWithTheAthleteRole() {
		var email = uniqueEmail("athlete");

		var response = signUpAthlete(email, PASSWORD, "Riley Stone");

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		var token = jwts.decode(response.getBody().get("token").asString());
		var id = UUID.fromString(token.getSubject());
		assertThat(token.getClaimAsString("role")).isEqualTo("ATHLETE");
		assertThat(accounts.find(id)).contains(new AccountView(id, email, "Riley Stone", Role.ATHLETE));
		assertThat(me(token.getTokenValue())).contains(id.toString()).contains("\"ATHLETE\"");
	}

	@Test
	void anAthleteCanSignInAfterSigningUp() {
		var email = uniqueEmail("athlete");
		var signUpToken = signUpAthlete(email, PASSWORD, "Riley Stone").getBody().get("token").asString();

		var response = api.anonymous().post().uri("/api/v1/auth/sign-in")
			.body(Map.of("email", email.toUpperCase(Locale.ROOT), "password", PASSWORD))
			.retrieve().toEntity(JsonNode.class);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		var token = jwts.decode(response.getBody().get("token").asString());
		assertThat(token.getSubject()).isEqualTo(jwts.decode(signUpToken).getSubject());
		assertThat(token.getClaimAsString("role")).isEqualTo("ATHLETE");
		assertThat(me(token.getTokenValue())).contains("\"ATHLETE\"");
	}

	@Test
	void theStoredPasswordIsABcryptHash() {
		var email = uniqueEmail("athlete");
		signUpAthlete(email, PASSWORD, "Riley Stone");

		var stored = jdbc.queryForObject("select password_hash from account where email = ?", String.class, email);

		assertThat(stored).startsWith("$2").doesNotContain(PASSWORD);
		assertThat(passwords.matches(PASSWORD, stored)).isTrue();
	}

	@Test
	void anEmailAlreadyUsedByAnAthleteIsAConflict() {
		var email = uniqueEmail("athlete");
		signUpAthlete(email, PASSWORD, "Riley Stone");

		var response = signUpAthlete(email.toUpperCase(Locale.ROOT), "another long password", "Sam Reyes");

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
		assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
	}

	@Test
	void anEmailAlreadyUsedByACoachIsAConflict() {
		var email = uniqueEmail("coach");
		api.anonymous().post().uri("/api/v1/auth/coaches")
			.body(Map.of("email", email, "password", PASSWORD, "name", "Jordan Vale"))
			.retrieve().toEntity(JsonNode.class);

		var response = signUpAthlete(email, PASSWORD, "Riley Stone");

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
		"name     | athlete@example.test | twelve chars | ' '",
		"email    | not-an-email         | twelve chars | Riley Stone",
		"password | athlete@example.test | eleven char  | Riley Stone",
		// 19 four-byte characters: 19 characters, 76 bytes, past bcrypt's 72.
		"password | athlete@example.test | 💪💪💪💪💪💪💪💪💪💪💪💪💪💪💪💪💪💪💪 | Riley Stone",
	})
	void anInvalidSignUpNamesTheField(String field, String email, String password, String name) {
		var response = signUpAthlete(email, password, name);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(response.getBody().get("errors").findValuesAsString("field")).containsOnly(field);
	}

	private ResponseEntity<JsonNode> signUpAthlete(String email, String password, String name) {
		return api.anonymous().post().uri("/api/v1/auth/athletes")
			.body(Map.of("email", email, "password", password, "name", name))
			.retrieve().toEntity(JsonNode.class);
	}

	private String me(String token) {
		var response = api.withToken(token).get().uri("/api/v1/me").retrieve().toEntity(String.class);
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		return response.getBody();
	}

	private static String uniqueEmail(String prefix) {
		return prefix + "-" + UUID.randomUUID() + "@example.test";
	}

}

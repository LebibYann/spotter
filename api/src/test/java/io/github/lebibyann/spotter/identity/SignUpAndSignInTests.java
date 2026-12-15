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

@IntegrationTest
class SignUpAndSignInTests {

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
	void aNewCoachGetsATokenForTheirAccount() {
		var email = uniqueEmail();

		var response = signUp(email, PASSWORD, "Jordan Vale");

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		var token = jwts.decode(response.getBody().get("token").asString());
		var id = UUID.fromString(token.getSubject());
		assertThat(token.getClaimAsString("role")).isEqualTo("COACH");
		assertThat(accounts.find(id)).contains(new AccountView(id, email, "Jordan Vale", Role.COACH));
		assertThat(me(token.getTokenValue())).contains(id.toString()).contains("\"COACH\"");
	}

	@Test
	void theSignInTokenNamesTheSameAccountWhateverTheEmailCase() {
		var email = uniqueEmail();
		var signUpToken = signUp(email, PASSWORD, "Jordan Vale").getBody().get("token").asString();

		var response = signIn(email.toUpperCase(Locale.ROOT), PASSWORD);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		var token = response.getBody().get("token").asString();
		assertThat(jwts.decode(token).getSubject()).isEqualTo(jwts.decode(signUpToken).getSubject());
		assertThat(me(token)).contains(jwts.decode(signUpToken).getSubject());
	}

	@Test
	void theStoredPasswordIsABcryptHash() {
		var email = uniqueEmail();
		signUp(email, PASSWORD, "Jordan Vale");

		var stored = jdbc.queryForObject("select password_hash from account where email = ?", String.class, email);

		assertThat(stored).startsWith("$2").doesNotContain(PASSWORD);
		assertThat(passwords.matches(PASSWORD, stored)).isTrue();
	}

	@Test
	void aWrongPasswordAndAnUnknownEmailGetTheSameAnswer() {
		var email = uniqueEmail();
		signUp(email, PASSWORD, "Jordan Vale");

		var wrongPassword = api.anonymous().post().uri("/api/v1/auth/sign-in")
			.body(Map.of("email", email, "password", "not the password")).retrieve().toEntity(String.class);
		var unknownEmail = api.anonymous().post().uri("/api/v1/auth/sign-in")
			.body(Map.of("email", uniqueEmail(), "password", "not the password")).retrieve().toEntity(String.class);

		assertThat(wrongPassword.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
		assertThat(wrongPassword.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(unknownEmail.getStatusCode()).isEqualTo(wrongPassword.getStatusCode());
		assertThat(unknownEmail.getBody()).isEqualTo(wrongPassword.getBody());
	}

	@Test
	void aSecondSignUpWithTheSameEmailInAnotherCaseIsAConflict() {
		var email = uniqueEmail();
		signUp(email, PASSWORD, "Jordan Vale");

		var response = signUp(email.toUpperCase(Locale.ROOT), "another long password", "Sam Reyes");

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
		assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
		"name     | coach@example.test | twelve chars | ' '",
		"email    | not-an-email       | twelve chars | Jordan Vale",
		"password | coach@example.test | eleven char  | Jordan Vale",
		// 19 four-byte characters: 19 characters, 76 bytes, past bcrypt's 72.
		"password | coach@example.test | 💪💪💪💪💪💪💪💪💪💪💪💪💪💪💪💪💪💪💪 | Jordan Vale",
	})
	void anInvalidSignUpNamesTheField(String field, String email, String password, String name) {
		var response = signUp(email, password, name);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
		var errors = response.getBody().get("errors");
		assertThat(errors.findValuesAsString("field")).containsOnly(field);
		// Interface copy is in English (D23), even for a browser that asks for French.
		assertThat(errors.get(0).get("message").asString()).matches("[ -~]+");
	}

	private ResponseEntity<JsonNode> signUp(String email, String password, String name) {
		return api.anonymous().post().uri("/api/v1/auth/coaches")
			.header("Accept-Language", "fr-FR")
			.body(Map.of("email", email, "password", password, "name", name))
			.retrieve().toEntity(JsonNode.class);
	}

	private ResponseEntity<JsonNode> signIn(String email, String password) {
		return api.anonymous().post().uri("/api/v1/auth/sign-in")
			.body(Map.of("email", email, "password", password)).retrieve().toEntity(JsonNode.class);
	}

	private String me(String token) {
		var response = api.withToken(token).get().uri("/api/v1/me").retrieve().toEntity(String.class);
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		return response.getBody();
	}

	private static String uniqueEmail() {
		return "coach-" + UUID.randomUUID() + "@example.test";
	}

}

package io.github.lebibyann.spotter.identity;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.lebibyann.spotter.Api;
import io.github.lebibyann.spotter.IntegrationTest;
import io.github.lebibyann.spotter.shared.security.Role;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import tools.jackson.databind.JsonNode;

/** `GET /api/v1/me` tells the front end who is signed in: id, role and the name the user menu shows. */
@IntegrationTest
class MeTests {

	@Autowired
	private Api api;

	@Autowired
	private JwtDecoder jwts;

	@Autowired
	private JdbcTemplate jdbc;

	@Test
	void aCoachSeesTheirOwnNameAndRole() {
		var coach = CoachFixture.signUp(api, jwts, "Jordan Vale");

		var me = me(coach.client().get().uri("/api/v1/me").retrieve().toEntity(JsonNode.class));

		assertThat(me.get("id").asString()).isEqualTo(coach.id().toString());
		assertThat(me.get("role").asString()).isEqualTo("COACH");
		assertThat(me.get("name").asString()).isEqualTo("Jordan Vale");
	}

	@Test
	void anAthleteSeesTheirOwnNameAndRole() {
		var athlete = AthleteFixture.signUp(api, jwts, "Sam Okafor");

		var me = me(athlete.client().get().uri("/api/v1/me").retrieve().toEntity(JsonNode.class));

		assertThat(me.get("id").asString()).isEqualTo(athlete.id().toString());
		assertThat(me.get("role").asString()).isEqualTo("ATHLETE");
		assertThat(me.get("name").asString()).isEqualTo("Sam Okafor");
	}

	@Test
	void anAdminSeesTheirOwnNameAndRole() {
		var id = UUID.randomUUID();
		jdbc.update("INSERT INTO account (id, email, password_hash, name, role) VALUES (?, ?, 'unused', ?, 'ADMIN')",
			id, "admin-" + id + "@example.test", "Riley Admin");

		var me = me(api.as(id, Role.ADMIN).get().uri("/api/v1/me").retrieve().toEntity(JsonNode.class));

		assertThat(me.get("role").asString()).isEqualTo("ADMIN");
		assertThat(me.get("name").asString()).isEqualTo("Riley Admin");
	}

	@Test
	void twoUsersEachSeeOnlyTheirOwnName() {
		var coach = CoachFixture.signUp(api, jwts, "Jordan Vale");
		var athlete = AthleteFixture.signUp(api, jwts, "Sam Okafor");

		assertThat(me(coach.client().get().uri("/api/v1/me").retrieve().toEntity(JsonNode.class)).get("name")
			.asString()).isEqualTo("Jordan Vale");
		assertThat(me(athlete.client().get().uri("/api/v1/me").retrieve().toEntity(JsonNode.class)).get("name")
			.asString()).isEqualTo("Sam Okafor");
	}

	@Test
	void aTokenForNoAccountAnswers404() {
		var response = api.as(UUID.randomUUID(), Role.COACH).get().uri("/api/v1/me").retrieve()
			.toBodilessEntity();

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
	}

	private static JsonNode me(org.springframework.http.ResponseEntity<JsonNode> response) {
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		return response.getBody();
	}

}

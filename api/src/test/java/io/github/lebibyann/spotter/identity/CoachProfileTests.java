package io.github.lebibyann.spotter.identity;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.lebibyann.spotter.Api;
import io.github.lebibyann.spotter.IntegrationTest;
import io.github.lebibyann.spotter.shared.security.Role;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import tools.jackson.databind.JsonNode;

@IntegrationTest
class CoachProfileTests {

	@Autowired
	private Api api;

	@Autowired
	private JwtDecoder jwts;

	@Test
	void aCoachWhoSavedNothingHasTheirNameAndAnEmptyProfile() {
		var coach = CoachFixture.signUp(api, jwts, "Jordan Vale");

		var profile = read(coach);

		assertThat(profile.get("id").asString()).isEqualTo(coach.id().toString());
		assertThat(profile.get("name").asString()).isEqualTo("Jordan Vale");
		assertThat(profile.get("bio").asString()).isEmpty();
		assertThat(profile.get("sports")).isEmpty();
	}

	@Test
	void aCoachSetsTheirBioAndSportsAndReadsThemBack() {
		var coach = CoachFixture.signUp(api, jwts, "Jordan Vale");

		var saved = coach.client().put().uri("/api/v1/coach/profile")
			.body(Map.of("bio", "Ten years in strength sport.", "sports", List.of("Powerlifting", "Rowing")))
			.retrieve().toEntity(JsonNode.class);

		assertThat(saved.getStatusCode()).isEqualTo(HttpStatus.OK);
		var profile = read(coach);
		assertThat(profile.get("name").asString()).isEqualTo("Jordan Vale");
		assertThat(profile.get("bio").asString()).isEqualTo("Ten years in strength sport.");
		assertThat(profile.get("sports").valueStream().map(JsonNode::asString)).containsExactly("Powerlifting", "Rowing");
		assertThat(saved.getBody()).isEqualTo(profile);
	}

	@Test
	void aSecondSaveReplacesTheFirst() {
		var coach = CoachFixture.signUp(api, jwts, "Jordan Vale");
		save(coach, "First bio", List.of("Rowing"));

		save(coach, "Second bio", List.of("Climbing"));

		var profile = read(coach);
		assertThat(profile.get("bio").asString()).isEqualTo("Second bio");
		assertThat(profile.get("sports").valueStream().map(JsonNode::asString)).containsExactly("Climbing");
	}

	@Test
	void sportsAreStrippedAndKeptOnceWhateverTheLetterCase() {
		var coach = CoachFixture.signUp(api, jwts, "Jordan Vale");

		save(coach, "", List.of("  Rowing ", "rowing", "Climbing"));

		assertThat(read(coach).get("sports").valueStream().map(JsonNode::asString)).containsExactly("Rowing", "Climbing");
	}

	@Test
	void eachCoachHasTheirOwnProfile() {
		var jordan = CoachFixture.signUp(api, jwts, "Jordan Vale");
		var sam = CoachFixture.signUp(api, jwts, "Sam Reyes");

		save(jordan, "Jordan's bio", List.of("Rowing"));

		assertThat(read(sam).get("bio").asString()).isEmpty();
		assertThat(read(sam).get("name").asString()).isEqualTo("Sam Reyes");
	}

	static List<Object[]> invalidProfiles() {
		return List.of(
			new Object[] { "bio", Map.of("bio", "x".repeat(2001), "sports", List.of()) },
			new Object[] { "sports", Map.of("bio", "", "sports", List.of("1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11")) },
			new Object[] { "sports[0]", Map.of("bio", "", "sports", List.of(" ")) },
			new Object[] { "sports[0]", Map.of("bio", "", "sports", List.of("x".repeat(51))) },
			new Object[] { "bio", Map.of("sports", List.of()) },
			new Object[] { "sports", Map.of("bio", "") });
	}

	@ParameterizedTest
	@MethodSource("invalidProfiles")
	void anInvalidProfileNamesTheField(String field, Map<String, Object> body) {
		var coach = CoachFixture.signUp(api, jwts, "Jordan Vale");

		var response = coach.client().put().uri("/api/v1/coach/profile").body(body).retrieve().toEntity(JsonNode.class);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(response.getBody().get("errors").findValuesAsString("field")).containsOnly(field);
	}

	@Test
	void anAthleteCannotReadOrSetACoachProfile() {
		var athlete = api.as(UUID.randomUUID(), Role.ATHLETE);

		var get = athlete.get().uri("/api/v1/coach/profile").retrieve().toBodilessEntity();
		var put = athlete.put().uri("/api/v1/coach/profile").body(Map.of("bio", "", "sports", List.of()))
			.retrieve().toBodilessEntity();

		assertThat(get.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
		assertThat(put.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
	}

	@Test
	void aCallerWithoutATokenIsRefused() {
		var response = api.anonymous().get().uri("/api/v1/coach/profile").retrieve().toBodilessEntity();

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
	}

	@Test
	void aTokenForAnAccountThatDoesNotExistAnswers404() {
		var ghost = api.as(UUID.randomUUID(), Role.COACH);

		var get = ghost.get().uri("/api/v1/coach/profile").retrieve().toBodilessEntity();
		var put = ghost.put().uri("/api/v1/coach/profile").body(Map.of("bio", "", "sports", List.of()))
			.retrieve().toBodilessEntity();

		assertThat(get.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(put.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
	}

	private static JsonNode read(CoachFixture coach) {
		var response = coach.client().get().uri("/api/v1/coach/profile").retrieve().toEntity(JsonNode.class);
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		return response.getBody();
	}

	private static void save(CoachFixture coach, String bio, List<String> sports) {
		var response = coach.client().put().uri("/api/v1/coach/profile")
			.body(Map.of("bio", bio, "sports", sports)).retrieve().toBodilessEntity();
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
	}

}

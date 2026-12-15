package io.github.lebibyann.spotter.identity;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.lebibyann.spotter.Api;
import io.github.lebibyann.spotter.IntegrationTest;
import io.github.lebibyann.spotter.shared.security.Role;
import java.util.HashMap;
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
class CoachSettingsTests {

	@Autowired
	private Api api;

	@Autowired
	private JwtDecoder jwts;

	@Autowired
	private Coaches coaches;

	@Test
	void aCoachWhoSavedNothingHasTheDefaults() {
		var coach = CoachFixture.signUp(api, jwts, "Jordan Vale");

		var settings = read(coach);

		assertThat(settings.get("maxAthletes").isNull()).isTrue();
		assertThat(settings.get("autoAccept").asBoolean()).isFalse();
		assertThat(settings.get("acceptsSubscriptions").asBoolean()).isTrue();
		assertThat(settings.get("acceptsExternalReviews").asBoolean()).isFalse();
		assertThat(coaches.settingsOf(coach.id())).isEqualTo(new CoachSettingsView(null, false, true, false));
	}

	@Test
	void aCoachSetsTheirSettingsAndReadsThemBack() {
		var coach = CoachFixture.signUp(api, jwts, "Jordan Vale");

		var saved = coach.client().put().uri("/api/v1/coach/settings")
			.body(settings(12, true, false, true)).retrieve().toEntity(JsonNode.class);

		assertThat(saved.getStatusCode()).isEqualTo(HttpStatus.OK);
		var settings = read(coach);
		assertThat(settings.get("maxAthletes").asInt()).isEqualTo(12);
		assertThat(settings.get("autoAccept").asBoolean()).isTrue();
		assertThat(settings.get("acceptsSubscriptions").asBoolean()).isFalse();
		assertThat(settings.get("acceptsExternalReviews").asBoolean()).isTrue();
		assertThat(saved.getBody()).isEqualTo(settings);
		assertThat(coaches.settingsOf(coach.id())).isEqualTo(new CoachSettingsView(12, true, false, true));
	}

	@Test
	void aNullMaximumRemovesTheLimit() {
		var coach = CoachFixture.signUp(api, jwts, "Jordan Vale");
		save(coach, settings(5, false, true, false));

		save(coach, settings(null, false, true, false));

		assertThat(read(coach).get("maxAthletes").isNull()).isTrue();
		assertThat(coaches.settingsOf(coach.id()).maxAthletes()).isNull();
	}

	@Test
	void anotherCoachCannotReadTheSettingsOfTheFirst() {
		var jordan = CoachFixture.signUp(api, jwts, "Jordan Vale");
		var sam = CoachFixture.signUp(api, jwts, "Sam Reyes");
		save(jordan, settings(3, true, false, true));

		var seenBySam = read(sam);
		var jordansProfile = sam.client().get().uri("/api/v1/coaches/{id}", jordan.id()).retrieve().toEntity(JsonNode.class);
		var directory = sam.client().get().uri("/api/v1/coaches?query={q}", "Jordan Vale").retrieve().toEntity(String.class);

		// Sam's route has no id, so it can only ever show Sam's own settings.
		assertThat(seenBySam.get("maxAthletes").isNull()).isTrue();
		assertThat(seenBySam.get("autoAccept").asBoolean()).isFalse();
		// What the public sees of Jordan is whether they take subscriptions, nothing of the settings.
		for (var text : List.of(jordansProfile.getBody().toString(), directory.getBody())) {
			assertThat(text).doesNotContain("maxAthletes", "autoAccept", "acceptsExternalReviews");
		}
		assertThat(jordansProfile.getBody().get("takesSubscriptions").asBoolean()).isFalse();
	}

	static List<Object[]> invalidSettings() {
		return List.of(
			new Object[] { "maxAthletes", settings(0, false, true, false) },
			new Object[] { "maxAthletes", settings(-1, false, true, false) },
			new Object[] { "autoAccept", without("autoAccept") },
			new Object[] { "acceptsSubscriptions", without("acceptsSubscriptions") },
			new Object[] { "acceptsExternalReviews", without("acceptsExternalReviews") });
	}

	@ParameterizedTest
	@MethodSource("invalidSettings")
	void invalidSettingsNameTheField(String field, Map<String, Object> body) {
		var coach = CoachFixture.signUp(api, jwts, "Jordan Vale");

		var response = coach.client().put().uri("/api/v1/coach/settings").body(body).retrieve().toEntity(JsonNode.class);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(response.getBody().get("errors").findValuesAsString("field")).containsOnly(field);
	}

	@Test
	void anAthleteCannotReadOrSetCoachSettings() {
		var athlete = api.as(UUID.randomUUID(), Role.ATHLETE);

		var get = athlete.get().uri("/api/v1/coach/settings").retrieve().toBodilessEntity();
		var put = athlete.put().uri("/api/v1/coach/settings").body(settings(1, false, true, false))
			.retrieve().toBodilessEntity();

		assertThat(get.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
		assertThat(put.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
	}

	@Test
	void aCallerWithoutATokenIsRefused() {
		var response = api.anonymous().get().uri("/api/v1/coach/settings").retrieve().toBodilessEntity();

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
	}

	@Test
	void aTokenForAnAccountThatDoesNotExistCannotSaveSettings() {
		var response = api.as(UUID.randomUUID(), Role.COACH).put().uri("/api/v1/coach/settings")
			.body(settings(1, false, true, false)).retrieve().toBodilessEntity();

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
	}

	private static Map<String, Object> settings(Integer max, boolean autoAccept, boolean subscriptions, boolean reviews) {
		var body = new HashMap<String, Object>();
		body.put("maxAthletes", max);
		body.put("autoAccept", autoAccept);
		body.put("acceptsSubscriptions", subscriptions);
		body.put("acceptsExternalReviews", reviews);
		return body;
	}

	private static Map<String, Object> without(String field) {
		var body = settings(null, false, true, false);
		body.remove(field);
		return body;
	}

	private static JsonNode read(CoachFixture coach) {
		var response = coach.client().get().uri("/api/v1/coach/settings").retrieve().toEntity(JsonNode.class);
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		return response.getBody();
	}

	private static void save(CoachFixture coach, Map<String, Object> body) {
		var response = coach.client().put().uri("/api/v1/coach/settings").body(body).retrieve().toBodilessEntity();
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
	}

}

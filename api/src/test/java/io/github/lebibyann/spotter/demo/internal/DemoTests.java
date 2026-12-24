package io.github.lebibyann.spotter.demo.internal;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.lebibyann.spotter.Api;
import io.github.lebibyann.spotter.IntegrationTest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.JsonNodeFactory;

/**
 * The one-click demo sign-in on seeded demo data, reset so one visitor's changes do not stay (D39,
 * D41). Its own application context, with the demo enabled, so the other tests never see demo data.
 */
@IntegrationTest
@TestPropertySource(properties = "spotter.demo.enabled=true")
class DemoTests {

	@Autowired
	private Api api;

	@Autowired
	private DemoReset reset;

	@Test
	void theSignInPageCanAskWhetherTheDemoRuns() {
		assertThat(api.anonymous().get().uri("/api/v1/auth/demo").retrieve().toBodilessEntity().getStatusCode())
			.isEqualTo(HttpStatus.NO_CONTENT);
	}

	@Test
	void oneClickSignsInTheDemoCoachOrTheDemoAthlete() {
		assertThat(me(demo("coach")).get("role").asString()).isEqualTo("COACH");
		assertThat(me(demo("athlete")).get("role").asString()).isEqualTo("ATHLETE");
	}

	@Test
	void theDemoAccountsTellTheirNameToTheUserMenu() {
		assertThat(me(demo("coach")).get("name").asString()).isNotBlank();
		assertThat(me(demo("athlete")).get("name").asString()).isNotBlank();
	}

	@Test
	void aDemoSignInStaysSignedInWithARefreshTokenLikeAnyOther() {
		var signedIn = api.anonymous().post().uri("/api/v1/auth/demo/athlete").retrieve().toEntity(JsonNode.class);
		var cookie = signedIn.getHeaders().getFirst(HttpHeaders.SET_COOKIE);
		assertThat(cookie).startsWith("spotter_refresh=").contains("; HttpOnly", "; SameSite=Strict");

		var refreshed = api.anonymous().post().uri("/api/v1/auth/refresh")
			.header(HttpHeaders.COOKIE, cookie.substring(0, cookie.indexOf(';'))).retrieve().toEntity(JsonNode.class);

		assertThat(refreshed.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(refreshed.getBody().get("demo").asBoolean()).isTrue();
		assertThat(me(api.withToken(refreshed.getBody().get("token").asString())).get("id"))
			.isEqualTo(me(api.withToken(signedIn.getBody().get("token").asString())).get("id"));
	}

	@Test
	void theSeedTellsTheMilestoneStory() {
		var coach = demo("coach");
		var athlete = demo("athlete");
		var state = state(coach, athlete);

		assertThat(state.get("profile")).isEqualTo(List.of("Powerlifting", "Strength training"));
		assertThat(state.get("programs")).isEqualTo(List.of("Four-week strength block v2"));
		assertThat(state.get("athletes")).isEqualTo(3);
		assertThat(state.get("plan")).isEqualTo(12);
		assertThat(state.get("editedByHand")).isEqualTo(1);
		assertThat(state.get("logged")).isEqualTo(4);
		assertThat(state.get("loggedOnVersion1")).isEqualTo(4);
		assertThat((Integer) state.get("maxes")).isGreaterThanOrEqualTo(4);
	}

	@Test
	void aResetRestoresTheSeededStateWhateverAVisitorDid() {
		var coach = demo("coach");
		var athlete = demo("athlete");
		var seeded = state(coach, athlete);

		coach.post().uri("/api/v1/programs").body(Map.of("name", "A visitor's program")).retrieve().toBodilessEntity();
		coach.put().uri("/api/v1/coach/profile").body(Map.of("bio", "Changed", "sports", List.of("Rowing")))
			.retrieve().toBodilessEntity();
		logTodaysSession(athlete);
		var subscription = athlete.get().uri("/api/v1/athlete/subscription").retrieve().body(JsonNode.class);
		athlete.post().uri("/api/v1/subscriptions/" + subscription.get("id").asString() + "/end").retrieve()
			.toBodilessEntity();
		assertThat(state(coach, athlete)).isNotEqualTo(seeded);

		reset.reset();
		assertThat(state(coach, athlete)).isEqualTo(seeded);
		reset.reset();
		assertThat(state(coach, athlete)).isEqualTo(seeded);
	}

	@Test
	void aDemoAccountCannotBeSignedInWithAPassword() {
		var response = api.anonymous().post().uri("/api/v1/auth/sign-in")
			.body(Map.of("email", "coach@demo.spotter.invalid", "password", "any password at all"))
			.retrieve().toBodilessEntity();

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
	}

	@Test
	void aRealAthleteCannotSubscribeToTheDemoCoach() {
		var demoCoach = me(demo("coach")).get("id").asString();
		var token = api.anonymous().post().uri("/api/v1/auth/athletes")
			.body(Map.of("email", "athlete-" + UUID.randomUUID() + "@example.test",
				"password", "correct horse battery", "name", "Avery Quinn"))
			.retrieve().body(JsonNode.class).get("token").asString();

		var response = api.withToken(token).post().uri("/api/v1/coaches/" + demoCoach + "/subscriptions")
			.retrieve().toBodilessEntity();

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
	}

	/** Logs the first session not yet logged with one set of its first exercise. */
	private static void logTodaysSession(RestClient athlete) {
		for (var session : athlete.get().uri("/api/v1/athlete/plan").retrieve().body(JsonNode.class).get("sessions")) {
			if (!session.get("logged").asBoolean()) {
				var exercise = session.get("exercises").get(0).get("exerciseId").asString();
				var response = athlete.post().uri("/api/v1/athlete/sessions/" + session.get("id").asString() + "/log")
					.body(Map.of("sets", List.of(Map.of("exerciseId", exercise, "kg", 50, "reps", 5, "rpe", 7))))
					.retrieve().toBodilessEntity();
				assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
				return;
			}
		}
	}

	private RestClient demo(String role) {
		var response = api.anonymous().post().uri("/api/v1/auth/demo/" + role).retrieve().toEntity(JsonNode.class);
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		return api.withToken(response.getBody().get("token").asString());
	}

	private static JsonNode me(RestClient client) {
		return client.get().uri("/api/v1/me").retrieve().body(JsonNode.class);
	}

	/** What a visitor sees, without ids, which a reset renews. */
	private static Map<String, Object> state(RestClient coach, RestClient athlete) {
		var profile = new ArrayList<String>();
		coach.get().uri("/api/v1/coach/profile").retrieve().body(JsonNode.class).get("sports")
			.forEach(sport -> profile.add(sport.asString()));
		var programs = new ArrayList<String>();
		coach.get().uri("/api/v1/programs").retrieve().body(JsonNode.class)
			.forEach(program -> programs.add(program.get("name").asString() + " v" + program.get("latestVersion").asInt()));
		var athletes = coach.get().uri("/api/v1/coach/subscriptions?status=ACTIVE").retrieve().body(JsonNode.class).size();
		var athleteId = me(athlete).get("id").asString();
		// Once the athlete ends the subscription, the coach no longer reads their plan (R1).
		var coachView = coach.get().uri("/api/v1/athletes/" + athleteId + "/plan").retrieve().toEntity(JsonNode.class);
		var plan = coachView.getStatusCode().is2xxSuccessful() ? coachView.getBody().get("sessions")
			: JsonNodeFactory.instance.arrayNode();
		var edited = 0;
		var logged = 0;
		for (var session : plan) {
			edited += session.get("editedByHand").asBoolean() ? 1 : 0;
			logged += session.get("logged").asBoolean() ? 1 : 0;
		}
		var loggedOnVersion1 = 0;
		for (var session : athlete.get().uri("/api/v1/athlete/plan").retrieve().body(JsonNode.class).get("sessions")) {
			loggedOnVersion1 += session.get("logged").asBoolean() && session.get("version").asInt() == 1 ? 1 : 0;
		}
		var maxes = athlete.get().uri("/api/v1/athlete/maxes").retrieve().body(JsonNode.class).size();
		return Map.of("profile", profile, "programs", programs, "athletes", athletes, "plan", plan.size(),
			"editedByHand", edited, "logged", logged, "loggedOnVersion1", loggedOnVersion1, "maxes", maxes);
	}

}

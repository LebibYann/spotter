package io.github.lebibyann.spotter.journal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.github.lebibyann.spotter.Api;
import io.github.lebibyann.spotter.IntegrationTest;
import io.github.lebibyann.spotter.shared.security.Role;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

/**
 * A coach reads the maxes of an athlete they coach now, and the sessions of the plans that coach
 * assigned. Anyone else gets 404 (R1).
 */
@IntegrationTest
class CoachReadsTests {

	// The application's clock is UTC, so "today" is the same day here and in the service.
	private static final LocalDate TODAY = LocalDate.now(ZoneOffset.UTC);

	@Autowired
	private Api api;

	@Autowired
	private JwtDecoder jwts;

	@Test
	void theCoachReadsTheAthletesSessionsWithTheirLogsLikeTheAthleteDoes() {
		var coach = signUp("coaches", Role.COACH);
		var athlete = signUp("athletes", Role.ATHLETE);
		subscribe(athlete, coach);
		assignProgram(coach, athlete);
		recordMax(athlete, squat(), "150", TODAY.minusDays(7));
		log(athlete, todaysSession(athlete), squat(), "100");

		var response = get(coach.client(), sessionsUri(athlete, TODAY, TODAY.plusDays(6)));

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody())
			.isEqualTo(get(athlete.client(), ownSessionsUri(TODAY, TODAY.plusDays(6))).getBody());
		var session = response.getBody().get("sessions").get(0);
		assertThat(session.get("log").get("sets").get(0).get("kg").decimalValue()).isEqualByComparingTo("100");
		// The only session is today's, so a range on either side of it holds none.
		for (var uri : List.of(sessionsUri(athlete, TODAY.minusDays(2), TODAY.minusDays(1)),
				sessionsUri(athlete, TODAY.plusDays(1), TODAY.plusDays(2)))) {
			assertThat(get(coach.client(), uri).getBody().get("sessions")).as(uri).isEmpty();
		}
	}

	@Test
	void theCoachReadsTheCurrentMaxOfEachExerciseAndTheWholeHistory() {
		var coach = signUp("coaches", Role.COACH);
		var athlete = signUp("athletes", Role.ATHLETE);
		subscribe(athlete, coach);
		recordMax(athlete, squat(), "140", TODAY.minusDays(30));
		recordMax(athlete, squat(), "145", TODAY.minusDays(3));
		recordMax(athlete, bench(), "90", TODAY.minusDays(10));

		var response = get(coach.client(), maxesUri(athlete));

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody().get("current"))
			.extracting(max -> max.get("exerciseId").asString(), max -> max.get("kg").asInt())
			.containsExactlyInAnyOrder(tuple(squat().toString(), 145), tuple(bench().toString(), 90));
		assertThat(response.getBody().get("history"))
			.extracting(max -> max.get("exerciseId").asString(), max -> max.get("kg").asInt(),
				max -> max.get("on").asString(), max -> max.get("source").asString())
			.containsExactly(
				tuple(squat().toString(), 145, TODAY.minusDays(3).toString(), "TESTED"),
				tuple(bench().toString(), 90, TODAY.minusDays(10).toString(), "TESTED"),
				tuple(squat().toString(), 140, TODAY.minusDays(30).toString(), "TESTED"));
	}

	@Test
	void theCoachNextDoorGets404() {
		var coach = signUp("coaches", Role.COACH);
		var athlete = signUp("athletes", Role.ATHLETE);
		subscribe(athlete, coach);
		var nextDoor = signUp("coaches", Role.COACH);

		assertNotFound(nextDoor, athlete);
		assertThat(get(coach.client(), maxesUri(athlete)).getStatusCode()).isEqualTo(HttpStatus.OK);
	}

	@Test
	void anEndedSubscriptionHidesEvenWhatWasLoggedDuringIt() {
		var coach = signUp("coaches", Role.COACH);
		var athlete = signUp("athletes", Role.ATHLETE);
		var subscription = subscribe(athlete, coach);
		assignProgram(coach, athlete);
		log(athlete, todaysSession(athlete), squat(), "100");
		assertThat(get(coach.client(), sessionsUri(athlete, TODAY, TODAY)).getStatusCode()).isEqualTo(HttpStatus.OK);

		assertThat(athlete.client().post().uri("/api/v1/subscriptions/{id}/end", subscription).retrieve()
			.toBodilessEntity().getStatusCode()).isEqualTo(HttpStatus.OK);

		assertNotFound(coach, athlete);
	}

	@Test
	void theNewCoachSeesEveryMaxButNoSessionFromTheFormerCoachsPlan() {
		var former = signUp("coaches", Role.COACH);
		var athlete = signUp("athletes", Role.ATHLETE);
		subscribe(athlete, former);
		assignProgram(former, athlete);
		recordMax(athlete, squat(), "150", TODAY.minusDays(7));
		var formers = todaysSession(athlete);
		log(athlete, formers, squat(), "100");

		var next = signUp("coaches", Role.COACH);
		subscribe(athlete, next);

		assertThat(get(next.client(), sessionsUri(athlete, TODAY, TODAY)).getBody().get("sessions")).isEmpty();
		var maxes = get(next.client(), maxesUri(athlete)).getBody();
		assertThat(maxes.get("current")).hasSize(1);
		assertThat(maxes.get("history")).extracting(max -> max.get("kg").asInt()).containsExactly(150);
		assertNotFound(former, athlete);

		assignProgram(next, athlete);

		// The athlete now has both sessions today; the new coach sees only the one they assigned.
		assertThat(get(athlete.client(), ownSessionsUri(TODAY, TODAY)).getBody().get("sessions")).hasSize(2);
		var sessions = get(next.client(), sessionsUri(athlete, TODAY, TODAY)).getBody().get("sessions");
		assertThat(sessions).hasSize(1);
		assertThat(sessions.get(0).get("id").asString()).isNotEqualTo(formers.toString());
		assertThat(sessions.get(0).get("log").isNull()).isTrue();
	}

	@Test
	void aPendingRequestGivesNoAccessAndOnlyACoachUsesTheseEndpoints() {
		var coach = signUp("coaches", Role.COACH);
		var athlete = signUp("athletes", Role.ATHLETE);
		request(athlete, coach);

		assertNotFound(coach, athlete);
		assertNotFound(athlete, athlete);
		assertThat(get(api.anonymous(), maxesUri(athlete)).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
		assertThat(get(api.anonymous(), sessionsUri(athlete, TODAY, TODAY)).getStatusCode())
			.isEqualTo(HttpStatus.UNAUTHORIZED);
	}

	@Test
	void aRangeTheAthletesEndpointRefusesAnswers400() {
		var coach = signUp("coaches", Role.COACH);
		var athlete = signUp("athletes", Role.ATHLETE);
		subscribe(athlete, coach);

		assertThat(get(coach.client(), sessionsUri(athlete, TODAY, TODAY.plusDays(92))).getStatusCode())
			.isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(get(coach.client(), sessionsUri(athlete, TODAY, TODAY.minusDays(1))).getStatusCode())
			.isEqualTo(HttpStatus.BAD_REQUEST);
	}

	// Fixtures. Each test signs up its own users, so tests sharing the database never meet.

	private record UserFixture(UUID id, RestClient client) {
	}

	private void assertNotFound(UserFixture caller, UserFixture athlete) {
		for (var uri : List.of(sessionsUri(athlete, TODAY, TODAY), maxesUri(athlete))) {
			var response = get(caller.client(), uri);
			assertThat(response.getStatusCode()).as(uri).isEqualTo(HttpStatus.NOT_FOUND);
			assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
		}
	}

	private UserFixture signUp(String kind, Role role) {
		var response = api.anonymous().post().uri("/api/v1/auth/" + kind)
			.body(Map.of("email", "read-" + UUID.randomUUID() + "@example.test", "password", "correct horse battery",
				"name", "Robin Lifter"))
			.retrieve().body(JsonNode.class);
		var id = UUID.fromString(jwts.decode(response.get("token").asString()).getSubject());
		return new UserFixture(id, api.as(id, role));
	}

	private static String request(UserFixture athlete, UserFixture coach) {
		return athlete.client().post().uri("/api/v1/coaches/{id}/subscriptions", coach.id()).retrieve()
			.body(JsonNode.class).get("id").asString();
	}

	private static String subscribe(UserFixture athlete, UserFixture coach) {
		var id = request(athlete, coach);
		assertThat(coach.client().post().uri("/api/v1/coach/subscriptions/{id}/accept", id).retrieve()
			.toBodilessEntity().getStatusCode()).isEqualTo(HttpStatus.OK);
		return id;
	}

	/** A one-week program from today: one session today with three sets of squat. */
	private void assignProgram(UserFixture coach, UserFixture athlete) {
		var program = post(coach.client(), "/api/v1/programs", Map.of("name", "Block " + UUID.randomUUID()))
			.getBody().get("id").asString();
		var revision = get(coach.client(), "/api/v1/programs/" + program).getBody().get("draft").get("revision").asLong();
		var exercise = Map.of("exerciseId", squat(), "sets", 3, "reps", 5, "restSeconds", 120, "loadType",
			"PERCENT_OF_MAX", "loadValue", 80);
		var weeks = List.of(Map.of("sessions", List.of(Map.of("exercises", List.of(exercise)))));
		assertThat(coach.client().put().uri("/api/v1/programs/{id}/draft", program).contentType(MediaType.APPLICATION_JSON)
			.body(Map.of("revision", revision, "weeks", weeks)).retrieve().toBodilessEntity().getStatusCode())
			.isEqualTo(HttpStatus.OK);
		assertThat(coach.client().post().uri("/api/v1/programs/{id}/versions", program).retrieve().toBodilessEntity()
			.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		assertThat(post(coach.client(), "/api/v1/programs/" + program + "/assignments",
			Map.of("athleteIds", List.of(athlete.id()), "startOn", TODAY.toString())).getStatusCode())
			.isEqualTo(HttpStatus.CREATED);
	}

	private static UUID todaysSession(UserFixture athlete) {
		return UUID.fromString(get(athlete.client(), ownSessionsUri(TODAY, TODAY)).getBody().get("sessions").get(0)
			.get("id").asString());
	}

	private static void log(UserFixture athlete, UUID planned, UUID exerciseId, String kg) {
		var set = Map.of("exerciseId", exerciseId, "kg", kg, "reps", 5, "rpe", 8);
		assertThat(post(athlete.client(), "/api/v1/athlete/sessions/" + planned + "/log", Map.of("sets", List.of(set)))
			.getStatusCode()).isEqualTo(HttpStatus.CREATED);
	}

	private static void recordMax(UserFixture athlete, UUID exerciseId, String kg, LocalDate on) {
		assertThat(post(athlete.client(), "/api/v1/athlete/maxes",
			Map.of("exerciseId", exerciseId, "kg", kg, "testedOn", on.toString())).getStatusCode())
			.isEqualTo(HttpStatus.CREATED);
	}

	private UUID squat() {
		return exercise("Back Squat");
	}

	private UUID bench() {
		return exercise("Bench Press");
	}

	private UUID exercise(String name) {
		var list = api.as(UUID.randomUUID(), Role.COACH).get().uri("/api/v1/exercises?query={q}", name).retrieve()
			.body(JsonNode.class);
		for (var exercise : list) {
			if (exercise.get("name").asString().equals(name)) {
				return UUID.fromString(exercise.get("id").asString());
			}
		}
		throw new IllegalStateException("No shared exercise named " + name);
	}

	private static String sessionsUri(UserFixture athlete, LocalDate from, LocalDate to) {
		return "/api/v1/athletes/" + athlete.id() + "/sessions?from=" + from + "&to=" + to;
	}

	private static String ownSessionsUri(LocalDate from, LocalDate to) {
		return "/api/v1/athlete/sessions?from=" + from + "&to=" + to;
	}

	private static String maxesUri(UserFixture athlete) {
		return "/api/v1/athletes/" + athlete.id() + "/maxes";
	}

	private static ResponseEntity<JsonNode> post(RestClient client, String uri, Map<String, ?> body) {
		return client.post().uri(uri).contentType(MediaType.APPLICATION_JSON).body(body).retrieve().toEntity(JsonNode.class);
	}

	private static ResponseEntity<JsonNode> get(RestClient client, String uri) {
		return client.get().uri(uri).retrieve().toEntity(JsonNode.class);
	}

}

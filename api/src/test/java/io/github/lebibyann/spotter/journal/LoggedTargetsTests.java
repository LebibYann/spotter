package io.github.lebibyann.spotter.journal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.github.lebibyann.spotter.Api;
import io.github.lebibyann.spotter.IntegrationTest;
import io.github.lebibyann.spotter.shared.security.Role;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

/**
 * The coach reads the kilograms the athlete was given: computed from the current max for an upcoming
 * session (R3), stored with the log for a logged one, and each logged set compared with it (R9).
 */
@IntegrationTest
class LoggedTargetsTests {

	private static final LocalDate TODAY = LocalDate.now(Api.ZONE);

	@Autowired
	private Api api;

	@Autowired
	private JwtDecoder jwts;

	@Autowired
	private JdbcTemplate jdbc;

	@Test
	void anUpcomingSessionGivesTheTargetInKgOrSaysTheMaxIsMissing() {
		var athlete = coachedAthleteWithPlan();
		recordMax(athlete, squat(), "150", TODAY.minusDays(7));

		var today = coachSession(athlete, 0);

		assertThat(targets(today)).containsExactly(tuple(squat().toString(), "KG", "120"),
			tuple(bench().toString(), "NO_MAX", null), tuple(row().toString(), "RPE", "7"));
		assertThat(today.get("exercises")).allSatisfy(exercise -> {
			assertThat(exercise.get("done").isNull()).isTrue();
			assertThat(exercise.get("marks")).isEmpty();
		});
	}

	@Test
	void aLaterMaxNeverChangesTheTargetALogStored() {
		var athlete = coachedAthleteWithPlan();
		recordMax(athlete, squat(), "150", TODAY.minusDays(7));
		log(athlete, sessionId(athlete, 0), List.of(set(squat(), "120", 5, "8")));

		recordMax(athlete, squat(), "200", TODAY);

		assertThat(targets(coachSession(athlete, 0))).first().isEqualTo(tuple(squat().toString(), "KG", "120"));
		// The session still to come follows the new max (R3).
		assertThat(targets(coachSession(athlete, 1))).first().isEqualTo(tuple(squat().toString(), "KG", "160"));

		correct(athlete, sessionId(athlete, 0), List.of(set(squat(), "117.5", 5, "8")));

		var corrected = coachSession(athlete, 0);
		assertThat(targets(corrected)).first().isEqualTo(tuple(squat().toString(), "KG", "120"));
		assertThat(corrected.get("exercises").get(0).get("done").get(0).get("marks").get(0).asString())
			.isEqualTo("LOAD_BELOW_TARGET");
		// The athlete reads the same stored target.
		assertThat(ownSession(athlete, 0)).isEqualTo(corrected);
	}

	@Test
	void theLogMarksALoadBelowTargetMissingRepsAndAnRpeOneAbovePlan() {
		var athlete = coachedAthleteWithPlan();
		recordMax(athlete, squat(), "150", TODAY.minusDays(7));
		log(athlete, sessionId(athlete, 0), List.of(
			set(squat(), "120", 5, "8"), set(squat(), "117.5", 5, "8"), set(squat(), "120", 4, "9"),
			set(bench(), "50", 8, "8"), set(bench(), "50", 8, "8"), set(bench(), "50", 8, "8"),
			set(row(), "60", 10, "8"), set(row(), "60", 10, "7.5")));

		var exercises = coachSession(athlete, 0).get("exercises");

		var squat = exercises.get(0);
		assertThat(setMarks(squat)).containsExactly(List.of(), List.of("LOAD_BELOW_TARGET"), List.of("REPS_MISSING"));
		assertThat(marks(squat.get("marks"))).containsExactly("LOAD_BELOW_TARGET", "REPS_MISSING");
		assertThat(squat.get("done")).extracting(done -> done.get("kg").decimalValue())
			.usingElementComparator(BigDecimal::compareTo)
			.containsExactly(new BigDecimal("120"), new BigDecimal("117.5"), new BigDecimal("120"));
		// No max when logged, so no load to fall short of; the estimate the log made changes nothing (R3, R4).
		var bench = exercises.get(1);
		assertThat(bench.get("target").get("kind").asString()).isEqualTo("NO_MAX");
		assertThat(marks(bench.get("marks"))).isEmpty();
		// Two of three sets logged: the exercise misses reps even though each set is fine on reps.
		var row = exercises.get(2);
		assertThat(setMarks(row)).containsExactly(List.of("RPE_ABOVE_PLAN"), List.of());
		assertThat(marks(row.get("marks"))).containsExactly("REPS_MISSING", "RPE_ABOVE_PLAN");
	}

	@Test
	void anOlderLogWithoutAStoredTargetSaysSoInsteadOfGuessing() {
		var athlete = coachedAthleteWithPlan();
		recordMax(athlete, squat(), "150", TODAY.minusDays(7));
		var session = sessionId(athlete, 0);
		log(athlete, session, List.of(set(squat(), "100", 3, "8"), set(row(), "60", 10, "9")));
		// A log made before targets were stored.
		jdbc.update("update logged_session set targets = null where planned_session_id = ?", session);

		var exercises = coachSession(athlete, 0).get("exercises");

		assertThat(exercises.get(0).get("target").get("kind").asString()).isEqualTo("NOT_RECORDED");
		assertThat(exercises.get(0).get("target").get("value").isNull()).isTrue();
		assertThat(setMarks(exercises.get(0))).containsExactly(List.of("REPS_MISSING"));
		// An RPE comes from the plan alone, so it is still known.
		assertThat(exercises.get(2).get("target").get("kind").asString()).isEqualTo("RPE");
		assertThat(setMarks(exercises.get(2))).containsExactly(List.of("RPE_ABOVE_PLAN"));
	}

	@Test
	void theCoachNextDoorAndAFormerCoachGet404OnALoggedSession() {
		var coach = signUp("coaches", Role.COACH);
		var athlete = signUp("athletes", Role.ATHLETE);
		var subscription = subscribe(athlete, coach);
		assignProgram(coach, athlete);
		recordMax(athlete, squat(), "150", TODAY.minusDays(7));
		log(athlete, sessionId(athlete, 0), List.of(set(squat(), "100", 3, "8")));
		var nextDoor = signUp("coaches", Role.COACH);

		assertNotFound(nextDoor, athlete);
		assertThat(get(coach.client(), sessionsUri(athlete)).getStatusCode()).isEqualTo(HttpStatus.OK);

		assertThat(athlete.client().post().uri("/api/v1/subscriptions/{id}/end", subscription).retrieve()
			.toBodilessEntity().getStatusCode()).isEqualTo(HttpStatus.OK);
		assertNotFound(coach, athlete);
	}

	// Fixtures. Each test signs up its own users, so tests sharing the database never meet.

	private record UserFixture(UUID id, RestClient client) {
	}

	private UserFixture coach;

	private UserFixture coachedAthleteWithPlan() {
		coach = signUp("coaches", Role.COACH);
		var athlete = signUp("athletes", Role.ATHLETE);
		subscribe(athlete, coach);
		assignProgram(coach, athlete);
		return athlete;
	}

	private JsonNode coachSession(UserFixture athlete, int index) {
		return get(coach.client(), sessionsUri(athlete)).getBody().get("sessions").get(index);
	}

	private static JsonNode ownSession(UserFixture athlete, int index) {
		return get(athlete.client(), "/api/v1/athlete/sessions?from=" + TODAY + "&to=" + TODAY.plusDays(6)).getBody()
			.get("sessions").get(index);
	}

	private static UUID sessionId(UserFixture athlete, int index) {
		return UUID.fromString(ownSession(athlete, index).get("id").asString());
	}

	private static List<org.assertj.core.groups.Tuple> targets(JsonNode session) {
		var targets = new ArrayList<org.assertj.core.groups.Tuple>();
		for (var exercise : session.get("exercises")) {
			var value = exercise.get("target").get("value");
			targets.add(tuple(exercise.get("exerciseId").asString(), exercise.get("target").get("kind").asString(),
				value.isNull() ? null : value.decimalValue().stripTrailingZeros().toPlainString()));
		}
		return targets;
	}

	private static List<List<String>> setMarks(JsonNode exercise) {
		var marks = new ArrayList<List<String>>();
		exercise.get("done").forEach(done -> marks.add(marks(done.get("marks"))));
		return marks;
	}

	private static List<String> marks(JsonNode marks) {
		var names = new ArrayList<String>();
		marks.forEach(mark -> names.add(mark.asString()));
		return names;
	}

	private void assertNotFound(UserFixture caller, UserFixture athlete) {
		var response = get(caller.client(), sessionsUri(athlete));
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
	}

	private UserFixture signUp(String kind, Role role) {
		var response = api.anonymous().post().uri("/api/v1/auth/" + kind)
			.body(Map.of("email", "target-" + UUID.randomUUID() + "@example.test", "password", "correct horse battery",
				"name", "Robin Lifter"))
			.retrieve().body(JsonNode.class);
		var id = UUID.fromString(jwts.decode(response.get("token").asString()).getSubject());
		return new UserFixture(id, api.as(id, role));
	}

	private static String subscribe(UserFixture athlete, UserFixture coach) {
		var id = athlete.client().post().uri("/api/v1/coaches/{id}/subscriptions", coach.id()).retrieve()
			.body(JsonNode.class).get("id").asString();
		assertThat(coach.client().post().uri("/api/v1/coach/subscriptions/{id}/accept", id).retrieve()
			.toBodilessEntity().getStatusCode()).isEqualTo(HttpStatus.OK);
		return id;
	}

	/**
	 * A one-week program from today. Today: squat 3 × 5 at 80 % of max, bench 3 × 8 at 70 % of max, row
	 * 3 × 10 at RPE 7. Three days later: squat 3 × 5 at 80 % of max.
	 */
	private void assignProgram(UserFixture coach, UserFixture athlete) {
		var program = post(coach.client(), "/api/v1/programs", Map.of("name", "Block " + UUID.randomUUID()))
			.getBody().get("id").asString();
		var revision = get(coach.client(), "/api/v1/programs/" + program).getBody().get("draft").get("revision").asLong();
		var squat = planned(squat(), 3, 5, "PERCENT_OF_MAX", 80);
		var first = Map.of("exercises", List.of(squat, planned(bench(), 3, 8, "PERCENT_OF_MAX", 70),
			planned(row(), 3, 10, "RPE", 7)));
		var weeks = List.of(Map.of("sessions", List.of(first, Map.of("exercises", List.of(squat)))));
		assertThat(coach.client().put().uri("/api/v1/programs/{id}/draft", program).contentType(MediaType.APPLICATION_JSON)
			.body(Map.of("revision", revision, "weeks", weeks)).retrieve().toBodilessEntity().getStatusCode())
			.isEqualTo(HttpStatus.OK);
		assertThat(coach.client().post().uri("/api/v1/programs/{id}/versions", program).retrieve().toBodilessEntity()
			.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		assertThat(post(coach.client(), "/api/v1/programs/" + program + "/assignments",
			Map.of("athleteIds", List.of(athlete.id()), "startOn", TODAY.toString())).getStatusCode())
			.isEqualTo(HttpStatus.CREATED);
	}

	private static Map<String, Object> planned(UUID exerciseId, int sets, int reps, String loadType, int loadValue) {
		return Map.of("exerciseId", exerciseId, "sets", sets, "reps", reps, "restSeconds", 120, "loadType", loadType,
			"loadValue", loadValue);
	}

	private static Map<String, Object> set(UUID exerciseId, String kg, int reps, String rpe) {
		return Map.of("exerciseId", exerciseId, "kg", kg, "reps", reps, "rpe", rpe);
	}

	private static void log(UserFixture athlete, UUID planned, List<Map<String, Object>> sets) {
		assertThat(post(athlete.client(), "/api/v1/athlete/sessions/" + planned + "/log", Map.of("sets", sets))
			.getStatusCode()).isEqualTo(HttpStatus.CREATED);
	}

	private static void correct(UserFixture athlete, UUID planned, List<Map<String, Object>> sets) {
		assertThat(athlete.client().put().uri("/api/v1/athlete/sessions/" + planned + "/log")
			.contentType(MediaType.APPLICATION_JSON).body(Map.of("sets", sets)).retrieve().toEntity(JsonNode.class)
			.getStatusCode()).isEqualTo(HttpStatus.OK);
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

	private UUID row() {
		return exercise("Barbell Row");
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

	private static String sessionsUri(UserFixture athlete) {
		return "/api/v1/athletes/" + athlete.id() + "/sessions?from=" + TODAY + "&to=" + TODAY.plusDays(6);
	}

	private static ResponseEntity<JsonNode> post(RestClient client, String uri, Map<String, ?> body) {
		return client.post().uri(uri).contentType(MediaType.APPLICATION_JSON).body(body).retrieve().toEntity(JsonNode.class);
	}

	private static ResponseEntity<JsonNode> get(RestClient client, String uri) {
		return client.get().uri(uri).retrieve().toEntity(JsonNode.class);
	}

}

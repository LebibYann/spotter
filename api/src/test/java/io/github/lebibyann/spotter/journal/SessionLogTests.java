package io.github.lebibyann.spotter.journal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.github.lebibyann.spotter.Api;
import io.github.lebibyann.spotter.IntegrationTest;
import io.github.lebibyann.spotter.PublishedEvents;
import io.github.lebibyann.spotter.shared.security.Role;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

/**
 * An athlete sees their sessions with computed loads (R3), logs what they did (R4) and corrects it for
 * 72 h (R6). The log keeps the version it followed (R2), and nobody else reaches it (R1).
 */
@IntegrationTest
class SessionLogTests {

	// The application's clock is UTC, so "today" is the same day here and in the service.
	private static final LocalDate TODAY = LocalDate.now(ZoneOffset.UTC);

	@Autowired
	private Api api;

	@Autowired
	private JwtDecoder jwts;

	@Autowired
	private JdbcClient jdbc;

	@Autowired
	private PublishedEvents events;

	@Autowired
	private Maxes maxes;

	@Test
	void theSessionsComeFromThePlanWithEachLoadComputedFromTheCurrentMax() {
		var athlete = coachedAthleteWithAProgram();
		recordMax(athlete, squat(), "142");

		var sessions = sessions(athlete, TODAY, TODAY.plusDays(2));

		assertThat(sessions).hasSize(1);
		var session = sessions.getFirst();
		assertThat(session.get("version").asInt()).isEqualTo(1);
		assertThat(session.get("log").isNull()).isTrue();
		// 80 % of 142 kg is 113.6 kg, rounded to the 2.5 kg increment.
		assertThat(session.get("exercises")).extracting(e -> e.get("exerciseId").asString(),
			e -> e.get("target").get("kind").asString(), e -> decimal(e.get("target").get("value")))
			.containsExactly(tuple(squat().toString(), "KG", new BigDecimal("112.50")),
				tuple(bench().toString(), "NO_MAX", null),
				tuple(bench().toString(), "KG", new BigDecimal("60.00")));
	}

	@Test
	void eachExerciseCarriesItsNameAndTypeIncludingTheCoachsOwn() {
		var athlete = coachedAthleteWithAProgram();
		var own = createExercise(athlete.coach(), "Tempo Split Squat", "BODYWEIGHT");
		var planned = todaysSession(athlete);
		assertThat(todays(athlete).get("exercises")).extracting(e -> e.get("name").asString(),
			e -> e.get("type").asString())
			.containsExactly(tuple("Back Squat", "WEIGHTED"), tuple("Bench Press", "WEIGHTED"),
				tuple("Bench Press", "WEIGHTED"));

		assertThat(editSession(athlete, planned, own, 90).getStatusCode()).isEqualTo(HttpStatus.OK);

		var exercise = todays(athlete).get("exercises").get(0);
		assertThat(exercise.get("name").asString()).isEqualTo("Tempo Split Squat");
		assertThat(exercise.get("type").asString()).isEqualTo("BODYWEIGHT");
		// The name travels with the session only: the library still hides it from everyone but its coach.
		for (var client : List.of(athlete.client(), coach().client())) {
			assertThat(get(client, "/api/v1/exercises?query=Tempo Split Squat").getBody()).isEmpty();
		}
	}

	@Test
	void anExerciseTheCoachDeletedHasNoNameOrType() {
		var athlete = coachedAthleteWithAProgram();
		var own = createExercise(athlete.coach(), "Sled Drag", "WEIGHTED");
		assertThat(editSession(athlete, todaysSession(athlete), own, 90).getStatusCode()).isEqualTo(HttpStatus.OK);

		assertThat(athlete.coach().client().delete().uri("/api/v1/exercises/{id}", own).retrieve().toBodilessEntity()
			.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

		var exercise = todays(athlete).get("exercises").get(0);
		assertThat(exercise.get("exerciseId").asString()).isEqualTo(own.toString());
		assertThat(exercise.get("name").isNull()).isTrue();
		assertThat(exercise.get("type").isNull()).isTrue();
	}

	@Test
	void loggingRecordsTheSetsAgainstTheVersionAndTheSessionStopsMoving() {
		var athlete = coachedAthleteWithAProgram();
		var planned = todaysSession(athlete);

		var response = log(athlete, planned, sets(squat(), "120", 5, "8.5"));

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		assertThat(response.getHeaders().getLocation()).hasPath("/api/v1/athlete/sessions/" + planned + "/log");
		var log = response.getBody();
		assertThat(log.get("version").asInt()).isEqualTo(1);
		assertThat(log.get("sets")).hasSize(1);
		assertThat(decimal(log.get("sets").get(0).get("rpe"))).isEqualByComparingTo("8.5");
		assertThat(log.get("correctedAt").isNull()).isTrue();
		assertThat(todays(athlete).get("log").get("sets")).isEqualTo(log.get("sets"));

		athlete.coach().publish(program(athlete), 500);

		var plan = get(athlete.client(), "/api/v1/athlete/plan").getBody().get("sessions");
		assertThat(plan.get(0).get("version").asInt()).isEqualTo(1);
		assertThat(plan.get(0).get("logged").asBoolean()).isTrue();
		assertThat(plan.get(1).get("version").asInt()).isEqualTo(2);
	}

	@Test
	void aSessionANewVersionMovedSaysToWhichVersion() {
		var athlete = coachedAthleteWithAProgram();
		assertThat(sessions(athlete, TODAY, TODAY.plusDays(3)))
			.allSatisfy(session -> assertThat(session.get("movedToVersion").isNull()).isTrue());

		athlete.coach().publish(program(athlete), 500);

		assertThat(sessions(athlete, TODAY, TODAY.plusDays(3)))
			.extracting(session -> session.get("version").asInt(), session -> session.get("movedToVersion").asInt())
			.containsExactly(tuple(2, 2), tuple(2, 2));

		athlete.coach().publish(program(athlete), 1000);

		assertThat(sessions(athlete, TODAY, TODAY.plusDays(3)))
			.extracting(session -> session.get("movedToVersion").asInt())
			.containsExactly(3, 3);
	}

	@Test
	void aSessionLoggedOrEditedByHandShowsNoMove() {
		var athlete = coachedAthleteWithAProgram();
		var today = todaysSession(athlete);
		var later = UUID.fromString(sessions(athlete, TODAY.plusDays(3), TODAY.plusDays(3)).getFirst().get("id").asString());
		assertThat(log(athlete, today, sets(squat(), "120", 5, "8.5")).getStatusCode()).isEqualTo(HttpStatus.CREATED);
		assertThat(editSession(athlete, later, 90).getStatusCode()).isEqualTo(HttpStatus.OK);

		athlete.coach().publish(program(athlete), 500);

		assertThat(sessions(athlete, TODAY, TODAY.plusDays(3)))
			.extracting(session -> session.get("version").asInt(), session -> session.get("movedToVersion").isNull())
			.containsExactly(tuple(1, true), tuple(1, true));
	}

	@Test
	void eachSetGoesThroughTheEstimatedMax() {
		var athlete = coachedAthleteWithAProgram();
		recordMax(athlete, squat(), "130");

		log(athlete, todaysSession(athlete), sets(squat(), "120", 5, "9"));

		// 120 × (1 + 5 / 30) = 140 kg, above the tested 130 kg (R4).
		assertThat(maxes.current(athlete.id(), squat())).hasValueSatisfying(kg -> assertThat(kg).isEqualByComparingTo("140"));
	}

	@Test
	void aSetWithoutLoadIsLoggedAndLeavesTheMaxAlone() {
		var athlete = coachedAthleteWithAProgram();

		assertThat(log(athlete, todaysSession(athlete), sets(squat(), "0", 8, "6")).getStatusCode())
			.isEqualTo(HttpStatus.CREATED);
		assertThat(maxes.current(athlete.id(), squat())).isEmpty();
	}

	@Test
	void loggingPublishesSessionLoggedForTracking() {
		var athlete = coachedAthleteWithAProgram();
		var planned = todaysSession(athlete);
		var sets = new ArrayList<Map<String, ?>>();
		sets.addAll(sets(squat(), "100", 5, "7"));
		sets.addAll(sets(bench(), "60", 8, "8"));

		log(athlete, planned, sets);

		assertThat(events.of(SessionLogged.class)).filteredOn(e -> e.athleteId().equals(athlete.id()))
			.singleElement()
			.satisfies(event -> {
				assertThat(event.plannedSessionId()).isEqualTo(planned);
				assertThat(event.programId()).isEqualTo(program(athlete));
				assertThat(event.version()).isEqualTo(1);
				assertThat(event.setsLogged()).isEqualTo(2);
				// 3 + 2 + 4 sets are planned.
				assertThat(event.setsPlanned()).isEqualTo(9);
				assertThat(event.on()).isEqualTo(TODAY);
			});
	}

	@Test
	void aSessionTheCoachEditedIsLoggedAsEditedAndCanNoLongerBeEdited() {
		var athlete = coachedAthleteWithAProgram();
		var planned = todaysSession(athlete);
		assertThat(editSession(athlete, planned, 90).getStatusCode()).isEqualTo(HttpStatus.OK);

		var response = log(athlete, planned, sets(squat(), "90", 5, "7"));

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		var session = todays(athlete);
		assertThat(session.get("editedByHand").asBoolean()).isTrue();
		assertThat(decimal(session.get("exercises").get(0).get("loadValue"))).isEqualByComparingTo("90");
		assertThat(events.of(SessionLogged.class)).filteredOn(e -> e.athleteId().equals(athlete.id()))
			.singleElement().satisfies(event -> assertThat(event.setsPlanned()).isEqualTo(5));
		assertProblem(editSession(athlete, planned, 95), HttpStatus.CONFLICT);
		assertThat(decimal(todays(athlete).get("exercises").get(0).get("loadValue"))).isEqualByComparingTo("90");
	}

	@Test
	void aSecondLogAnswers409AndKeepsTheFirst() {
		var athlete = coachedAthleteWithAProgram();
		var planned = todaysSession(athlete);
		log(athlete, planned, sets(squat(), "100", 5, "7"));

		assertProblem(log(athlete, planned, sets(squat(), "200", 1, "10")), HttpStatus.CONFLICT);

		assertThat(decimal(todays(athlete).get("log").get("sets").get(0).get("kg"))).isEqualByComparingTo("100");
		assertThat(events.of(SessionLogged.class)).filteredOn(e -> e.athleteId().equals(athlete.id())).hasSize(1);
	}

	@Test
	void anAthleteCorrectsALogAndItKeepsTheVersionItFollowed() {
		var athlete = coachedAthleteWithAProgram();
		var planned = todaysSession(athlete);
		log(athlete, planned, sets(squat(), "100", 5, "7"));
		athlete.coach().publish(program(athlete), 500);

		var response = correct(athlete, planned, sets(squat(), "105", 5, "7.5"));

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody().get("version").asInt()).isEqualTo(1);
		assertThat(response.getBody().get("correctedAt").isNull()).isFalse();
		var session = todays(athlete);
		assertThat(session.get("version").asInt()).isEqualTo(1);
		assertThat(decimal(session.get("log").get("sets").get(0).get("kg"))).isEqualByComparingTo("105");
	}

	@Test
	void correctingATypoBringsBackTheMaxFromBeforeIt() {
		var athlete = coachedAthleteWithAProgram();
		recordMax(athlete, squat(), "130");
		var planned = todaysSession(athlete);
		log(athlete, planned, sets(squat(), "1200", 5, "9"));

		correct(athlete, planned, sets(squat(), "100", 5, "9"));

		// 100 × (1 + 5 / 30) ≈ 116.67 kg stays below the tested 130 kg: only the test is left (R4).
		assertThat(currentMax(athlete, squat())).isEqualByComparingTo("130");
		assertThat(get(athlete.client(), "/api/v1/athlete/maxes/" + squat()).getBody())
			.extracting(entry -> entry.get("source").asString())
			.containsExactly("TESTED");
	}

	@Test
	void aCorrectionThatLowersAnHonestSetLowersItsEstimate() {
		var athlete = coachedAthleteWithAProgram();
		recordMax(athlete, squat(), "130");
		var planned = todaysSession(athlete);
		log(athlete, planned, sets(squat(), "120", 5, "9"));

		correct(athlete, planned, sets(squat(), "117", 5, "9"));

		// 117 × (1 + 5 / 30) = 136.5 kg, replacing the 140 kg of the first version (R4).
		assertThat(currentMax(athlete, squat())).isEqualByComparingTo("136.5");
	}

	@Test
	void aCorrectionAfter72HoursAnswers409() {
		var athlete = coachedAthleteWithAProgram();
		var planned = todaysSession(athlete);
		log(athlete, planned, sets(squat(), "100", 5, "7"));
		jdbc.sql("update logged_session set logged_at = now() - interval '72 hours' where planned_session_id = :id")
			.param("id", planned).update();

		assertProblem(correct(athlete, planned, sets(squat(), "105", 5, "7")), HttpStatus.CONFLICT);
		assertThat(decimal(todays(athlete).get("log").get("sets").get(0).get("kg"))).isEqualByComparingTo("100");
	}

	@Test
	void correctingASessionNeverLoggedAnswers404() {
		var athlete = coachedAthleteWithAProgram();

		assertProblem(correct(athlete, todaysSession(athlete), sets(squat(), "100", 5, "7")), HttpStatus.NOT_FOUND);
	}

	@Test
	void anotherAthletesSessionAnswers404() {
		var athlete = coachedAthleteWithAProgram();
		var planned = todaysSession(athlete);
		var other = coachedAthleteWithAProgram();

		assertProblem(log(other, planned, sets(squat(), "100", 5, "7")), HttpStatus.NOT_FOUND);
		log(athlete, planned, sets(squat(), "100", 5, "7"));
		assertProblem(correct(other, planned, sets(squat(), "1", 1, "1")), HttpStatus.NOT_FOUND);
		assertThat(sessions(other, TODAY, TODAY)).extracting(s -> s.get("id").asString())
			.doesNotContain(planned.toString());
		assertProblem(log(athlete, UUID.randomUUID(), sets(squat(), "100", 5, "7")), HttpStatus.NOT_FOUND);
	}

	@Test
	void theCoachNextDoorAndTheAthletesOwnCoachGet404() {
		var athlete = coachedAthleteWithAProgram();
		var planned = todaysSession(athlete);
		var nextDoor = coach();

		for (var client : List.of(nextDoor.client(), athlete.coach().client())) {
			assertProblem(log(client, planned, sets(squat(), "100", 5, "7")), HttpStatus.NOT_FOUND);
			assertProblem(correct(client, planned, sets(squat(), "100", 5, "7")), HttpStatus.NOT_FOUND);
			assertThat(get(client, sessionsUri(TODAY, TODAY)).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		}
		assertThat(get(api.anonymous(), sessionsUri(TODAY, TODAY)).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
	}

	@Test
	void anInvalidLogAnswers400() {
		var athlete = coachedAthleteWithAProgram();
		var planned = todaysSession(athlete);
		var front = UUID.randomUUID();

		for (var sets : List.of(List.<Map<String, ?>>of(), sets(squat(), "100", 5, "11"), sets(squat(), "100", 5, "0.5"),
				sets(squat(), "-1", 5, "7"), sets(squat(), "100", -1, "7"), sets(front, "100", 5, "7"))) {
			assertThat(log(athlete, planned, sets).getStatusCode()).as("%s", sets).isEqualTo(HttpStatus.BAD_REQUEST);
		}
		assertThat(todays(athlete).get("log").isNull()).isTrue();
	}

	@Test
	void anInvalidRangeAnswers400() {
		var athlete = coachedAthleteWithAProgram();

		assertThat(get(athlete.client(), sessionsUri(TODAY, TODAY.minusDays(1))).getStatusCode())
			.isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(get(athlete.client(), sessionsUri(TODAY, TODAY.plusDays(92))).getStatusCode())
			.isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(get(athlete.client(), "/api/v1/athlete/sessions?from=" + TODAY).getStatusCode())
			.isEqualTo(HttpStatus.BAD_REQUEST);
	}

	// Fixtures. Each test signs up its own users, so tests sharing the database never meet.

	private record UserFixture(UUID id, RestClient client) {
	}

	private record CoachFixture(UserFixture user, SessionLogTests tests) {

		RestClient client() {
			return user.client();
		}

		void publish(UUID program, int base) {
			tests.publish(this, program, base);
		}

	}

	private record AthleteFixture(UUID id, RestClient client, CoachFixture coach) {
	}

	private CoachFixture coach() {
		return new CoachFixture(signUp("coaches", Role.COACH), this);
	}

	/**
	 * An athlete subscribed to a new coach, who assigned them a one-week program from today: session 1
	 * today and session 2 three days later. Session 1 plans squat at 80 % of max, bench at 70 % of max
	 * and bench at a fixed load.
	 */
	private AthleteFixture coachedAthleteWithAProgram() {
		var coach = coach();
		var user = signUp("athletes", Role.ATHLETE);
		var request = user.client().post().uri("/api/v1/coaches/{id}/subscriptions", coach.user().id()).retrieve()
			.body(JsonNode.class);
		assertThat(coach.client().post().uri("/api/v1/coach/subscriptions/{id}/accept", request.get("id").asString())
			.retrieve().toBodilessEntity().getStatusCode()).isEqualTo(HttpStatus.OK);
		var program = UUID.fromString(post(coach.client(), "/api/v1/programs", Map.of("name", "Block " + UUID.randomUUID()))
			.getBody().get("id").asString());
		publish(coach, program, 0);
		var assigned = post(coach.client(), "/api/v1/programs/" + program + "/assignments",
			Map.of("athleteIds", List.of(user.id()), "startOn", TODAY.toString()));
		assertThat(assigned.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		return new AthleteFixture(user.id(), user.client(), coach);
	}

	/** Version {@code base} apart: a base of 0 gives the loads the fixture describes. */
	private void publish(CoachFixture coach, UUID program, int base) {
		var revision = get(coach.client(), "/api/v1/programs/" + program).getBody().get("draft").get("revision").asLong();
		var first = Map.of("exercises", List.of(
			exercise(squat(), 3, "PERCENT_OF_MAX", 80 + base),
			exercise(bench(), 2, "PERCENT_OF_MAX", 70 + base),
			exercise(bench(), 4, "KG", 60 + base)));
		var second = Map.of("exercises", List.of(exercise(squat(), 5, "KG", 100 + base)));
		var weeks = List.of(Map.of("sessions", List.of(first, second)));
		assertThat(coach.client().put().uri("/api/v1/programs/{id}/draft", program).contentType(MediaType.APPLICATION_JSON)
			.body(Map.of("revision", revision, "weeks", weeks)).retrieve().toBodilessEntity().getStatusCode())
			.isEqualTo(HttpStatus.OK);
		assertThat(coach.client().post().uri("/api/v1/programs/{id}/versions", program).retrieve().toBodilessEntity()
			.getStatusCode()).isEqualTo(HttpStatus.CREATED);
	}

	private UUID createExercise(CoachFixture coach, String name, String type) {
		var created = post(coach.client(), "/api/v1/exercises", Map.of("name", name, "type", type));
		assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		return UUID.fromString(created.getBody().get("id").asString());
	}

	/** The coach replaces the athlete's session with 5 × 5 of squat at {@code kilograms}, for them alone. */
	private ResponseEntity<JsonNode> editSession(AthleteFixture athlete, UUID planned, int kilograms) {
		return editSession(athlete, planned, squat(), kilograms);
	}

	private ResponseEntity<JsonNode> editSession(AthleteFixture athlete, UUID planned, UUID exerciseId, int kilograms) {
		return athlete.coach().client().put()
			.uri("/api/v1/athletes/{athleteId}/plan/sessions/{sessionId}", athlete.id(), planned)
			.contentType(MediaType.APPLICATION_JSON)
			.body(Map.of("exercises", List.of(exercise(exerciseId, 5, "KG", kilograms))))
			.retrieve().toEntity(JsonNode.class);
	}

	private static Map<String, ?> exercise(UUID exerciseId, int sets, String loadType, int loadValue) {
		return Map.of("exerciseId", exerciseId, "sets", sets, "reps", 5, "restSeconds", 120, "loadType", loadType,
			"loadValue", loadValue);
	}

	private UUID program(AthleteFixture athlete) {
		return UUID.fromString(todays(athlete).get("programId").asString());
	}

	private UserFixture signUp(String kind, Role role) {
		var response = api.anonymous().post().uri("/api/v1/auth/" + kind)
			.body(Map.of("email", "log-" + UUID.randomUUID() + "@example.test", "password", "correct horse battery",
				"name", "Robin Lifter"))
			.retrieve().body(JsonNode.class);
		var id = UUID.fromString(jwts.decode(response.get("token").asString()).getSubject());
		return new UserFixture(id, api.as(id, role));
	}

	private void recordMax(AthleteFixture athlete, UUID exerciseId, String kg) {
		assertThat(post(athlete.client(), "/api/v1/athlete/maxes",
			Map.of("exerciseId", exerciseId, "kg", kg, "testedOn", TODAY.minusDays(7).toString())).getStatusCode())
			.isEqualTo(HttpStatus.CREATED);
	}

	private static BigDecimal currentMax(AthleteFixture athlete, UUID exerciseId) {
		var response = get(athlete.client(), "/api/v1/athlete/maxes");
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		for (var max : response.getBody()) {
			if (max.get("exerciseId").asString().equals(exerciseId.toString())) {
				return decimal(max.get("kg"));
			}
		}
		throw new AssertionError("No current max for " + exerciseId);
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

	private static List<Map<String, ?>> sets(UUID exerciseId, String kg, int reps, String rpe) {
		var set = new HashMap<String, Object>();
		set.put("exerciseId", exerciseId);
		set.put("kg", new BigDecimal(kg));
		set.put("reps", reps);
		set.put("rpe", new BigDecimal(rpe));
		return List.of(set);
	}

	private UUID todaysSession(AthleteFixture athlete) {
		return UUID.fromString(todays(athlete).get("id").asString());
	}

	private JsonNode todays(AthleteFixture athlete) {
		var sessions = sessions(athlete, TODAY, TODAY);
		assertThat(sessions).hasSize(1);
		return sessions.getFirst();
	}

	private List<JsonNode> sessions(AthleteFixture athlete, LocalDate from, LocalDate to) {
		var response = get(athlete.client(), sessionsUri(from, to));
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		var sessions = new ArrayList<JsonNode>();
		response.getBody().get("sessions").forEach(sessions::add);
		return sessions;
	}

	private static String sessionsUri(LocalDate from, LocalDate to) {
		return "/api/v1/athlete/sessions?from=" + from + "&to=" + to;
	}

	private static ResponseEntity<JsonNode> log(AthleteFixture athlete, UUID planned, List<? extends Map<String, ?>> sets) {
		return log(athlete.client(), planned, sets);
	}

	private static ResponseEntity<JsonNode> log(RestClient client, UUID planned, List<? extends Map<String, ?>> sets) {
		return post(client, "/api/v1/athlete/sessions/" + planned + "/log", Map.of("sets", sets));
	}

	private static ResponseEntity<JsonNode> correct(AthleteFixture athlete, UUID planned,
			List<? extends Map<String, ?>> sets) {
		return correct(athlete.client(), planned, sets);
	}

	private static ResponseEntity<JsonNode> correct(RestClient client, UUID planned, List<? extends Map<String, ?>> sets) {
		return client.put().uri("/api/v1/athlete/sessions/" + planned + "/log").contentType(MediaType.APPLICATION_JSON)
			.body(Map.of("sets", sets)).retrieve().toEntity(JsonNode.class);
	}

	private static BigDecimal decimal(JsonNode node) {
		return node == null || node.isNull() ? null : node.decimalValue().setScale(2);
	}

	private static void assertProblem(ResponseEntity<JsonNode> response, HttpStatus status) {
		assertThat(response.getStatusCode()).isEqualTo(status);
		assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
	}

	private static ResponseEntity<JsonNode> post(RestClient client, String uri, Map<String, ?> body) {
		return client.post().uri(uri).contentType(MediaType.APPLICATION_JSON).body(body).retrieve().toEntity(JsonNode.class);
	}

	private static ResponseEntity<JsonNode> get(RestClient client, String uri) {
		return client.get().uri(uri).retrieve().toEntity(JsonNode.class);
	}

}

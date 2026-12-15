package io.github.lebibyann.spotter.programs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.github.lebibyann.spotter.Api;
import io.github.lebibyann.spotter.IntegrationTest;
import io.github.lebibyann.spotter.shared.security.Role;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

/** A coach assigns a program; each athlete's own plan follows new versions (D31, R2) while they are coached (R1). */
@IntegrationTest
class AthletePlanTests {

	// The application's clock is UTC, so "today" is the same day here and in the service.
	private static final LocalDate TODAY = LocalDate.now(ZoneOffset.UTC);

	@Autowired
	private Api api;

	@Autowired
	private JwtDecoder jwts;

	@Autowired
	private Schedule schedule;

	@Autowired
	private JdbcClient jdbc;

	@Test
	void assigningCopiesTheLatestVersionIntoEachAthletesPlan() {
		var coach = coach();
		var riley = athleteOf(coach);
		var casey = athleteOf(coach);
		var program = publishedProgram(coach, 2, 2);
		publish(coach, program, weeks(2, 2, 200));

		var response = assign(coach, program, TODAY, riley, casey);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		assertThat(response.getBody().get("assignments")).hasSize(2);
		assertThat(response.getBody().get("assignments").get(0).get("version").asInt()).isEqualTo(2);
		for (var athlete : List.of(riley, casey)) {
			var plan = sessions(get(athlete.client(), "/api/v1/athlete/plan"));
			assertThat(plan).extracting(s -> s.get("on").asString(), s -> s.get("week").asInt(),
				s -> s.get("session").asInt(), s -> s.get("version").asInt())
				.containsExactly(tuple(day(0), 1, 1, 2), tuple(day(3), 1, 2, 2), tuple(day(7), 2, 1, 2),
					tuple(day(10), 2, 2, 2));
			assertThat(load(plan.get(3))).isEqualByComparingTo("222");
			assertThat(plan.get(0).get("programId").asString()).isEqualTo(program.toString());
			assertThat(plan.get(0).get("logged").asBoolean()).isFalse();
			assertThat(plan.get(0).get("editedByHand").asBoolean()).isFalse();
			assertThat(sessions(get(coach.client(), "/api/v1/athletes/" + athlete.id() + "/plan"))).isEqualTo(plan);
		}
	}

	@Test
	void anAthleteNotSubscribedToTheCallerAnswers404AndNothingIsAssigned() {
		var coach = coach();
		var mine = athleteOf(coach);
		var otherCoach = coach();
		var theirs = athleteOf(otherCoach);
		var stranger = signUp("athletes", Role.ATHLETE);
		var program = publishedProgram(coach, 1, 1);

		for (var athletes : List.of(List.of(mine, theirs), List.of(mine, stranger), List.of(UserFixture.unknown(api)))) {
			assertProblem(assign(coach, program, TODAY, athletes.toArray(UserFixture[]::new)), HttpStatus.NOT_FOUND);
		}
		assertThat(sessions(get(mine.client(), "/api/v1/athlete/plan"))).isEmpty();
		assertThat(sessions(get(theirs.client(), "/api/v1/athlete/plan"))).isEmpty();
	}

	@Test
	void aProgramWithNoVersionAnswers409() {
		var coach = coach();
		var athlete = athleteOf(coach);
		var program = createProgram(coach);

		assertProblem(assign(coach, program, TODAY, athlete), HttpStatus.CONFLICT);
	}

	@Test
	void anotherCoachsProgramAnswers404() {
		var coach = coach();
		var otherCoach = coach();
		var athlete = athleteOf(otherCoach);
		var program = publishedProgram(coach, 1, 1);

		assertProblem(assign(otherCoach, program, TODAY, athlete), HttpStatus.NOT_FOUND);
		assertProblem(assign(otherCoach, UUID.randomUUID(), TODAY, athlete), HttpStatus.NOT_FOUND);
	}

	@Test
	void anInvalidAssignmentAnswers400() {
		var coach = coach();
		var athlete = athleteOf(coach);
		var program = publishedProgram(coach, 1, 1);

		for (Map<String, ?> body : List.of(Map.of("athleteIds", List.of(), "startOn", TODAY.toString()),
				Map.of("athleteIds", List.of(athlete.id())), Map.of("startOn", TODAY.toString()))) {
			assertThat(post(coach.client(), "/api/v1/programs/" + program + "/assignments", body).getStatusCode())
				.as("%s", body).isEqualTo(HttpStatus.BAD_REQUEST);
		}
	}

	@Test
	void onlyACoachAssignsAndOnlyAnAthleteReadsTheirOwnPlan() {
		var coach = coach();
		var athlete = athleteOf(coach);
		var program = publishedProgram(coach, 1, 1);

		assertThat(assign(athlete, program, TODAY, athlete).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
		assertThat(get(coach.client(), "/api/v1/athlete/plan").getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
		assertThat(get(athlete.client(), "/api/v1/athletes/" + athlete.id() + "/plan").getStatusCode())
			.isEqualTo(HttpStatus.FORBIDDEN);
		assertThat(get(api.anonymous(), "/api/v1/athlete/plan").getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
	}

	@Test
	void aNewAssignmentEndsThePreviousOneFromItsStartDate() {
		var coach = coach();
		var athlete = athleteOf(coach);
		var first = publishedProgram(coach, 2, 2);
		var second = publishedProgram(coach, 1, 1);
		assign(coach, first, TODAY, athlete);

		var response = assign(coach, second, TODAY.plusDays(7), athlete);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		var plan = sessions(get(athlete.client(), "/api/v1/athlete/plan"));
		assertThat(plan).extracting(s -> s.get("on").asString(), s -> s.get("programId").asString())
			.containsExactly(tuple(day(0), first.toString()), tuple(day(3), first.toString()),
				tuple(day(7), second.toString()));
	}

	@Test
	void publishingMovesUpcomingSessionsAndLeavesPastLoggedAndEditedOnes() {
		var coach = coach();
		var athlete = athleteOf(coach);
		var program = publishedProgram(coach, 2, 2);
		// Week 1 falls on 3 days ago and today, week 2 on days 4 and 7 from today.
		assign(coach, program, TODAY.minusDays(3), athlete);
		var planned = sessions(get(athlete.client(), "/api/v1/athlete/plan"));
		// Logging (#13) and hand edits (#29) arrive with their own issues; they set these columns.
		mark(planned.get(2), "logged_at");
		mark(planned.get(3), "edited_at");

		publish(coach, program, weeks(2, 2, 900));

		var plan = sessions(get(athlete.client(), "/api/v1/athlete/plan"));
		assertThat(plan).extracting(s -> s.get("on").asString(), s -> s.get("version").asInt(), this::load,
			s -> s.get("logged").asBoolean(), s -> s.get("editedByHand").asBoolean())
			.containsExactly(
				tuple(day(-3), 1, new BigDecimal("111.00"), false, false),
				tuple(day(0), 2, new BigDecimal("912.00"), false, false),
				tuple(day(4), 1, new BigDecimal("121.00"), true, false),
				tuple(day(7), 1, new BigDecimal("122.00"), false, true));
		assertThat(plan).extracting(s -> s.get("id")).containsExactlyElementsOf(planned.stream().map(s -> s.get("id")).toList());
	}

	@Test
	void aNewVersionAddsAndDropsUpcomingSessions() {
		var coach = coach();
		var athlete = athleteOf(coach);
		var program = publishedProgram(coach, 2, 2);
		assign(coach, program, TODAY, athlete);

		publish(coach, program, weeks(1, 3, 500));

		var plan = sessions(get(athlete.client(), "/api/v1/athlete/plan"));
		assertThat(plan).extracting(s -> s.get("on").asString(), s -> s.get("week").asInt(), s -> s.get("session").asInt(),
			s -> s.get("version").asInt())
			.containsExactly(tuple(day(0), 1, 1, 2), tuple(day(2), 1, 2, 2), tuple(day(4), 1, 3, 2));
	}

	@Test
	void theScheduleGivesTheAthletesSessionsBetweenTwoDates() {
		var coach = coach();
		var athlete = athleteOf(coach);
		var program = publishedProgram(coach, 2, 2);
		assign(coach, program, TODAY, athlete);

		var week = schedule.plannedFor(athlete.id(), TODAY.plusDays(3), TODAY.plusDays(7));

		assertThat(week).extracting(PlannedSessionView::on, PlannedSessionView::week, PlannedSessionView::session)
			.containsExactly(tuple(TODAY.plusDays(3), 1, 2), tuple(TODAY.plusDays(7), 2, 1));
		assertThat(week.getFirst().exercises().getFirst().loadType()).isEqualTo(LoadType.KG);
		assertThat(schedule.plannedFor(UUID.randomUUID(), TODAY, TODAY.plusDays(30))).isEmpty();
	}

	@Test
	void whenTheSubscriptionEndsTheAthleteKeepsThePlanAndTheCoachLosesAccess() {
		var coach = coach();
		var athlete = athleteOf(coach);
		var program = publishedProgram(coach, 2, 2);
		assign(coach, program, TODAY, athlete);
		var before = sessions(get(athlete.client(), "/api/v1/athlete/plan"));

		endSubscription(athlete);

		assertThat(get(coach.client(), "/api/v1/athletes/" + athlete.id() + "/plan").getStatusCode())
			.isEqualTo(HttpStatus.NOT_FOUND);
		assertProblem(assign(coach, program, TODAY, athlete), HttpStatus.NOT_FOUND);
		publish(coach, program, weeks(2, 2, 700));
		assertThat(sessions(get(athlete.client(), "/api/v1/athlete/plan"))).isEqualTo(before);
	}

	@Test
	void aNewCoachSeesOnlyWhatTheyAssigned() {
		var former = coach();
		var athlete = athleteOf(former);
		assign(former, publishedProgram(former, 1, 1), TODAY, athlete);
		var next = coach();
		subscribe(athlete, next);

		assertThat(sessions(get(next.client(), "/api/v1/athletes/" + athlete.id() + "/plan"))).isEmpty();
		assertThat(get(former.client(), "/api/v1/athletes/" + athlete.id() + "/plan").getStatusCode())
			.isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(sessions(get(athlete.client(), "/api/v1/athlete/plan"))).hasSize(1);
	}

	@Test
	void theCoachNextDoorGets404OnAnAthletesPlan() {
		var coach = coach();
		var athlete = athleteOf(coach);
		assign(coach, publishedProgram(coach, 1, 1), TODAY, athlete);
		var nextDoor = coach();

		assertThat(get(nextDoor.client(), "/api/v1/athletes/" + athlete.id() + "/plan").getStatusCode())
			.isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(get(nextDoor.client(), "/api/v1/athletes/" + UUID.randomUUID() + "/plan").getStatusCode())
			.isEqualTo(HttpStatus.NOT_FOUND);
	}

	/** A signed-up user and a client that acts as them. */
	private record UserFixture(UUID id, RestClient client) {

		static UserFixture unknown(Api api) {
			var id = UUID.randomUUID();
			return new UserFixture(id, api.as(id, Role.ATHLETE));
		}

	}

	private UserFixture coach() {
		return signUp("coaches", Role.COACH);
	}

	private UserFixture signUp(String kind, Role role) {
		var response = api.anonymous().post().uri("/api/v1/auth/" + kind)
			.body(Map.of("email", "plan-" + UUID.randomUUID() + "@example.test", "password", "correct horse battery",
				"name", "Sam Fielding"))
			.retrieve().body(JsonNode.class);
		var id = UUID.fromString(jwts.decode(response.get("token").asString()).getSubject());
		return new UserFixture(id, api.as(id, role));
	}

	/** A new athlete with an active subscription to the coach. */
	private UserFixture athleteOf(UserFixture coach) {
		var athlete = signUp("athletes", Role.ATHLETE);
		subscribe(athlete, coach);
		return athlete;
	}

	private void subscribe(UserFixture athlete, UserFixture coach) {
		var request = athlete.client().post().uri("/api/v1/coaches/{id}/subscriptions", coach.id()).retrieve()
			.body(JsonNode.class);
		var accepted = coach.client().post().uri("/api/v1/coach/subscriptions/{id}/accept", request.get("id").asString())
			.retrieve().toBodilessEntity();
		assertThat(accepted.getStatusCode()).isEqualTo(HttpStatus.OK);
	}

	private void endSubscription(UserFixture athlete) {
		var id = get(athlete.client(), "/api/v1/athlete/subscription").getBody().get("id").asString();
		assertThat(athlete.client().post().uri("/api/v1/subscriptions/{id}/end", id).retrieve().toBodilessEntity()
			.getStatusCode()).isEqualTo(HttpStatus.OK);
	}

	private UUID createProgram(UserFixture coach) {
		var body = post(coach.client(), "/api/v1/programs", Map.of("name", "Block " + UUID.randomUUID())).getBody();
		return UUID.fromString(body.get("id").asString());
	}

	/** A program whose version 1 has these weeks; session s of week w plans 100 + 10 w + s kg. */
	private UUID publishedProgram(UserFixture coach, int weeks, int sessionsPerWeek) {
		var program = createProgram(coach);
		publish(coach, program, weeks(weeks, sessionsPerWeek, 100));
		return program;
	}

	/** Replaces the draft and publishes it as the next version. */
	private void publish(UserFixture coach, UUID program, List<Map<String, ?>> weeks) {
		var revision = get(coach.client(), "/api/v1/programs/" + program).getBody().get("draft").get("revision").asLong();
		var saved = coach.client().put().uri("/api/v1/programs/{id}/draft", program).contentType(MediaType.APPLICATION_JSON)
			.body(Map.of("revision", revision, "weeks", weeks)).retrieve().toBodilessEntity();
		assertThat(saved.getStatusCode()).isEqualTo(HttpStatus.OK);
		HttpStatusCode published = coach.client().post().uri("/api/v1/programs/{id}/versions", program).retrieve()
			.toBodilessEntity().getStatusCode();
		assertThat(published).isEqualTo(HttpStatus.CREATED);
	}

	/** Session s of week w plans {@code base + 10 w + s} kg of squat, so each session is told apart. */
	private List<Map<String, ?>> weeks(int weeks, int sessionsPerWeek, int base) {
		var squat = squat();
		var result = new ArrayList<Map<String, ?>>();
		for (var w = 1; w <= weeks; w++) {
			var sessions = new ArrayList<Map<String, ?>>();
			for (var s = 1; s <= sessionsPerWeek; s++) {
				sessions.add(Map.of("exercises", List.of(Map.of("exerciseId", squat, "sets", 5, "reps", 5,
					"restSeconds", 180, "loadType", "KG", "loadValue", base + 10 * w + s))));
			}
			result.add(Map.of("sessions", sessions));
		}
		return result;
	}

	private UUID squat() {
		var list = api.as(UUID.randomUUID(), Role.COACH).get().uri("/api/v1/exercises?query={q}", "Back Squat").retrieve()
			.body(JsonNode.class);
		for (var exercise : list) {
			if (exercise.get("name").asString().equals("Back Squat")) {
				return UUID.fromString(exercise.get("id").asString());
			}
		}
		throw new IllegalStateException("No shared exercise named Back Squat");
	}

	private void mark(JsonNode session, String column) {
		jdbc.sql("update athlete_plan_session set " + column + " = now() where id = :id")
			.param("id", UUID.fromString(session.get("id").asString())).update();
	}

	private ResponseEntity<JsonNode> assign(UserFixture caller, UUID program, LocalDate startOn, UserFixture... athletes) {
		return post(caller.client(), "/api/v1/programs/" + program + "/assignments",
			Map.of("athleteIds", List.of(athletes).stream().map(UserFixture::id).toList(), "startOn", startOn.toString()));
	}

	private BigDecimal load(JsonNode session) {
		return session.get("exercises").get(0).get("loadValue").decimalValue().setScale(2);
	}

	private static List<JsonNode> sessions(ResponseEntity<JsonNode> response) {
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		var sessions = new ArrayList<JsonNode>();
		response.getBody().get("sessions").forEach(sessions::add);
		return sessions;
	}

	private static String day(int offset) {
		return TODAY.plusDays(offset).toString();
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

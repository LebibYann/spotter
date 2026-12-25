package io.github.lebibyann.spotter.tracking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.github.lebibyann.spotter.Api;
import io.github.lebibyann.spotter.IntegrationTest;
import io.github.lebibyann.spotter.shared.security.Role;
import java.time.LocalDate;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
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
 * A coach reads an athlete's adherence per week and per cycle (R5), from what the athlete logs and
 * corrects. Nobody else reaches it (R1).
 */
@IntegrationTest
class AdherenceTests {

	// The application's clock is UTC, so "today" is the same day here and in the service.
	private static final LocalDate TODAY = LocalDate.now(Api.ZONE);

	@Autowired
	private Api api;

	@Autowired
	private JwtDecoder jwts;

	@Test
	void aLoggedSessionCountsOnceHalfItsSetsAreLoggedRoundedUp() {
		var athlete = coachedAthleteWithAProgram();
		var sessions = plan(athlete);

		// Week 1: 3 of 5 sets is done (D36), 1 of 4 is not. Week 2: today's 2 of 5 is not done yet.
		assertThat(log(athlete, sessions.get(0), 3).getStatusCode()).isEqualTo(HttpStatus.CREATED);
		assertThat(log(athlete, sessions.get(1), 1).getStatusCode()).isEqualTo(HttpStatus.CREATED);
		assertThat(log(athlete, sessions.get(2), 2).getStatusCode()).isEqualTo(HttpStatus.CREATED);

		var cycle = singleCycle(athlete);
		assertThat(cycle.get("assignmentId").asString()).isEqualTo(athlete.assignmentId().toString());
		assertThat(counts(cycle)).containsExactly(1, 3);
		// The session ahead in week 2 is not due yet, so it is not counted.
		assertThat(cycle.get("weeks")).extracting(week -> week.get("week").asInt(), this::counts)
			.containsExactly(tuple(1, List.of(1, 2)),
				tuple(2, List.of(0, 1)));
	}

	@Test
	void aCorrectionWithin72HoursChangesTheCount() {
		var athlete = coachedAthleteWithAProgram();
		var today = plan(athlete).get(2);
		log(athlete, today, 2);

		assertThat(correct(athlete, today, 3).getStatusCode()).isEqualTo(HttpStatus.OK);

		assertThat(counts(singleCycle(athlete).get("weeks").get(1))).containsExactly(1, 1);

		assertThat(correct(athlete, today, 1).getStatusCode()).isEqualTo(HttpStatus.OK);

		assertThat(counts(singleCycle(athlete).get("weeks").get(1))).containsExactly(0, 1);
	}

	@Test
	void aSetAtZeroRepsDoesNotCountAsLogged() {
		var athlete = coachedAthleteWithAProgram();
		var sessions = plan(athlete);

		// Both sessions plan 5 sets and record all 5, the skipped ones at 0 reps: 3 done is done, 2 is not (D36).
		assertThat(log(athlete, sessions.get(0), 3, 2).getStatusCode()).isEqualTo(HttpStatus.CREATED);
		assertThat(log(athlete, sessions.get(2), 2, 3).getStatusCode()).isEqualTo(HttpStatus.CREATED);

		var weeks = singleCycle(athlete).get("weeks");
		assertThat(counts(weeks.get(0))).containsExactly(1, 2);
		assertThat(counts(weeks.get(1))).containsExactly(0, 1);

		assertThat(correct(athlete, sessions.get(0), 2, 3).getStatusCode()).isEqualTo(HttpStatus.OK);

		assertThat(counts(singleCycle(athlete).get("weeks").get(0))).containsExactly(0, 2);
	}

	@Test
	void nothingLoggedCountsEveryDueSessionAsPlanned() {
		var athlete = coachedAthleteWithAProgram();

		assertThat(counts(singleCycle(athlete))).containsExactly(0, 3);
	}

	@Test
	void anotherCoachAnAthleteOrAStrangerGets404() {
		var athlete = coachedAthleteWithAProgram();
		var otherCoach = signUp("coaches", Role.COACH);

		for (var client : List.of(otherCoach.client(), athlete.client(), api.as(UUID.randomUUID(), Role.COACH))) {
			assertProblem(adherence(client, athlete.id()), HttpStatus.NOT_FOUND);
		}
		assertThat(adherence(api.anonymous(), athlete.id()).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
	}

	@Test
	void aCoachWhoseAthleteEndedTheSubscriptionGets404() {
		var athlete = coachedAthleteWithAProgram();
		log(athlete, plan(athlete).get(0), 5);
		assertThat(adherence(athlete.coach(), athlete.id()).getStatusCode()).isEqualTo(HttpStatus.OK);

		assertThat(athlete.client().post().uri("/api/v1/subscriptions/{id}/end", athlete.subscriptionId()).retrieve()
			.toBodilessEntity().getStatusCode()).isEqualTo(HttpStatus.OK);

		assertProblem(adherence(athlete.coach(), athlete.id()), HttpStatus.NOT_FOUND);
	}

	@Test
	void aPastSessionDoneWithoutAMarkIsDoneAndWithAMarkIsShort() {
		var athlete = coachedAthleteWithAProgram();
		var sessions = plan(athlete);

		// Every planned set at the planned load and reps: no R9 mark.
		log(athlete, sessions.get(0), 5);
		// All 4 sets logged, one below the 100 kg target (R9).
		post(athlete.client(), "/api/v1/athlete/sessions/" + sessions.get(1) + "/log",
			Map.of("sets", List.of(set(5), set(5), set(5), Map.of("exerciseId", squat(), "kg", 95, "reps", 5, "rpe", 8))));

		assertThat(statuses(athlete)).containsExactly(entry(sessions.get(0), "DONE"), entry(sessions.get(1), "SHORT"),
			entry(sessions.get(2), null), entry(sessions.get(3), null));
	}

	@Test
	void aSessionDoneWithFewerSetsThanPlannedIsShort() {
		var athlete = coachedAthleteWithAProgram();
		var sessions = plan(athlete);

		// 3 of 5 is done (D36), and the missing sets are REPS_MISSING (R9).
		log(athlete, sessions.get(0), 3);

		assertThat(statuses(athlete).get(0)).isEqualTo(entry(sessions.get(0), "SHORT"));
	}

	@Test
	void aPastSessionNotLoggedOrLoggedBelowHalfItsSetsIsMissed() {
		var athlete = coachedAthleteWithAProgram();
		var sessions = plan(athlete);

		// 1 of 4 sets is below half.
		log(athlete, sessions.get(1), 1);

		assertThat(statuses(athlete)).containsExactly(entry(sessions.get(0), "MISSED"), entry(sessions.get(1), "MISSED"),
			entry(sessions.get(2), null), entry(sessions.get(3), null));
	}

	@Test
	void todaysSessionNotDoneHasNoStatusYet() {
		var athlete = coachedAthleteWithAProgram();
		var today = plan(athlete).get(2);

		assertThat(statuses(athlete).get(2)).isEqualTo(entry(today, null));

		// 2 of 5 sets is not done, and today is not past (D44).
		log(athlete, today, 2);

		assertThat(statuses(athlete).get(2)).isEqualTo(entry(today, null));
	}

	@Test
	void aFutureSessionHasNoStatusUntilItIsDone() {
		var athlete = coachedAthleteWithAProgram();
		var future = plan(athlete).get(3);

		assertThat(statuses(athlete).get(3)).isEqualTo(entry(future, null));

		log(athlete, future, 1);
		assertThat(statuses(athlete).get(3)).isEqualTo(entry(future, null));

		correct(athlete, future, 4);
		assertThat(statuses(athlete).get(3)).isEqualTo(entry(future, "DONE"));
	}

	@Test
	void eachWeekCountsAsDoneExactlyItsDoneAndShortSessions() {
		var athlete = coachedAthleteWithAProgram();
		var sessions = plan(athlete);
		log(athlete, sessions.get(0), 5);
		log(athlete, sessions.get(1), 2);
		log(athlete, sessions.get(2), 3);

		var body = adherence(athlete.coach(), athlete.id()).getBody();
		var doneByWeek = new TreeMap<Integer, Integer>();
		body.get("sessions").forEach(session -> {
			var status = session.get("status");
			if (!status.isNull() && !status.asString().equals("MISSED")) {
				doneByWeek.merge(session.get("week").asInt(), 1, Integer::sum);
			}
		});
		var weeks = body.get("cycles").get(0).get("weeks");
		assertThat(doneByWeek).containsExactly(Map.entry(1, weeks.get(0).get("done").asInt()),
			Map.entry(2, weeks.get(1).get("done").asInt()));
		assertThat(doneByWeek).containsExactly(Map.entry(1, 2), Map.entry(2, 1));
	}

	@Test
	void anotherCoachGets404NeverTheStatuses() {
		var athlete = coachedAthleteWithAProgram();
		log(athlete, plan(athlete).get(0), 5);
		var otherCoach = signUp("coaches", Role.COACH);

		var response = adherence(otherCoach.client(), athlete.id());

		assertProblem(response, HttpStatus.NOT_FOUND);
		assertThat(response.getBody().has("sessions")).isFalse();
	}

	// Fixtures. Each test signs up its own users, so tests sharing the database never meet.

	private record UserFixture(UUID id, RestClient client) {
	}

	private record AthleteFixture(UUID id, RestClient client, RestClient coach, UUID subscriptionId,
			UUID assignmentId) {
	}

	/**
	 * An athlete subscribed to a new coach, who assigned them a two-week program that started a week ago.
	 * Each week plans 5 sets of squat on its first day and 4 sets on its fourth: week 1 seven and four days
	 * ago, week 2 today and in three days.
	 */
	private AthleteFixture coachedAthleteWithAProgram() {
		var coach = signUp("coaches", Role.COACH);
		var user = signUp("athletes", Role.ATHLETE);
		var subscription = user.client().post().uri("/api/v1/coaches/{id}/subscriptions", coach.id()).retrieve()
			.body(JsonNode.class).get("id").asString();
		assertThat(coach.client().post().uri("/api/v1/coach/subscriptions/{id}/accept", subscription).retrieve()
			.toBodilessEntity().getStatusCode()).isEqualTo(HttpStatus.OK);
		var program = post(coach.client(), "/api/v1/programs", Map.of("name", "Block " + UUID.randomUUID())).getBody()
			.get("id").asString();
		var revision = get(coach.client(), "/api/v1/programs/" + program).getBody().get("draft").get("revision").asLong();
		var week = Map.of("sessions", List.of(session(5), session(4)));
		assertThat(coach.client().put().uri("/api/v1/programs/{id}/draft", program).contentType(MediaType.APPLICATION_JSON)
			.body(Map.of("revision", revision, "weeks", List.of(week, week))).retrieve().toBodilessEntity()
			.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(coach.client().post().uri("/api/v1/programs/{id}/versions", program).retrieve().toBodilessEntity()
			.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		var assigned = post(coach.client(), "/api/v1/programs/" + program + "/assignments",
			Map.of("athleteIds", List.of(user.id()), "startOn", TODAY.minusDays(7).toString()));
		assertThat(assigned.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		return new AthleteFixture(user.id(), user.client(), coach.client(), UUID.fromString(subscription),
			UUID.fromString(assigned.getBody().get("assignments").get(0).get("id").asString()));
	}

	private Map<String, ?> session(int sets) {
		return Map.of("exercises", List.of(Map.of("exerciseId", squat(), "sets", sets, "reps", 5, "restSeconds", 120,
			"loadType", "KG", "loadValue", 100)));
	}

	/** The athlete's sessions by date: week 1 day 1, week 1 day 4, week 2 day 1 (today), week 2 day 4. */
	private List<UUID> plan(AthleteFixture athlete) {
		var ids = new ArrayList<UUID>();
		get(athlete.client(), "/api/v1/athlete/plan").getBody().get("sessions")
			.forEach(session -> ids.add(UUID.fromString(session.get("id").asString())));
		assertThat(ids).hasSize(4);
		return ids;
	}

	private JsonNode singleCycle(AthleteFixture athlete) {
		var response = adherence(athlete.coach(), athlete.id());
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody().get("cycles")).hasSize(1);
		return response.getBody().get("cycles").get(0);
	}

	private List<Map.Entry<UUID, String>> statuses(AthleteFixture athlete) {
		var response = adherence(athlete.coach(), athlete.id());
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		var statuses = new ArrayList<Map.Entry<UUID, String>>();
		response.getBody().get("sessions").forEach(session -> {
			assertThat(session.get("assignmentId").asString()).isEqualTo(athlete.assignmentId().toString());
			var status = session.get("status");
			statuses.add(entry(UUID.fromString(session.get("plannedSessionId").asString()),
				status.isNull() ? null : status.asString()));
		});
		return statuses;
	}

	private static Map.Entry<UUID, String> entry(UUID session, String status) {
		return new AbstractMap.SimpleEntry<>(session, status);
	}

	private List<Integer> counts(JsonNode adherence) {
		return List.of(adherence.get("done").asInt(), adherence.get("planned").asInt());
	}

	private ResponseEntity<JsonNode> adherence(RestClient client, UUID athleteId) {
		return get(client, "/api/v1/athletes/" + athleteId + "/adherence");
	}

	private ResponseEntity<JsonNode> log(AthleteFixture athlete, UUID planned, int sets) {
		return log(athlete, planned, sets, 0);
	}

	private ResponseEntity<JsonNode> log(AthleteFixture athlete, UUID planned, int done, int skipped) {
		return post(athlete.client(), "/api/v1/athlete/sessions/" + planned + "/log",
			Map.of("sets", sets(done, skipped)));
	}

	private ResponseEntity<JsonNode> correct(AthleteFixture athlete, UUID planned, int sets) {
		return correct(athlete, planned, sets, 0);
	}

	private ResponseEntity<JsonNode> correct(AthleteFixture athlete, UUID planned, int done, int skipped) {
		return athlete.client().put().uri("/api/v1/athlete/sessions/" + planned + "/log")
			.contentType(MediaType.APPLICATION_JSON).body(Map.of("sets", sets(done, skipped))).retrieve()
			.toEntity(JsonNode.class);
	}

	/** {@code done} sets of 5 reps, then {@code skipped} sets recorded at 0 reps. */
	private List<Map<String, Object>> sets(int done, int skipped) {
		var sets = new ArrayList<>(Collections.nCopies(done, set(5)));
		sets.addAll(Collections.nCopies(skipped, set(0)));
		return sets;
	}

	private Map<String, Object> set(int reps) {
		return Map.<String, Object>of("exerciseId", squat(), "kg", 100, "reps", reps, "rpe", 8);
	}

	private UserFixture signUp(String kind, Role role) {
		var response = api.anonymous().post().uri("/api/v1/auth/" + kind)
			.body(Map.of("email", "adherence-" + UUID.randomUUID() + "@example.test", "password",
				"correct horse battery", "name", "Robin Lifter"))
			.retrieve().body(JsonNode.class);
		var id = UUID.fromString(jwts.decode(response.get("token").asString()).getSubject());
		return new UserFixture(id, api.as(id, role));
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

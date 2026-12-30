package io.github.lebibyann.spotter.programs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.github.lebibyann.spotter.Api;
import io.github.lebibyann.spotter.IntegrationTest;
import io.github.lebibyann.spotter.shared.security.Role;
import java.time.LocalDate;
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
 * A planned session has a title and a note, a planned exercise a note. They are frozen with the version
 * (D6), follow the athlete's plan like the rest of the content (D31, R2), and the athlete reads them in
 * the session.
 */
@IntegrationTest
class CoachNotesTests {

	private static final LocalDate TODAY = LocalDate.now(Api.ZONE);

	@Autowired
	private Api api;

	@Autowired
	private JwtDecoder jwts;

	@Autowired
	private JdbcClient jdbc;

	@Test
	void aVersionFreezesTheNotesAndTheAthleteReadsThemNextToEachExercise() {
		var coach = coach();
		var athlete = athleteOf(coach);
		var program = createProgram(coach);
		publish(coach, program, List.of(week(session("Heavy lower", "Long warm-up today.", "Keep the bar close."))));
		// A later draft does not reach the version (D6).
		saveDraft(coach, program, List.of(week(session("Changed", "Changed", "Changed"))));

		var version = get(coach.client(), "/api/v1/programs/" + program + "/versions/1").getBody();
		var frozen = version.get("weeks").get(0).get("sessions").get(0);
		assertThat(frozen.get("title").asString()).isEqualTo("Heavy lower");
		assertThat(frozen.get("note").asString()).isEqualTo("Long warm-up today.");
		assertThat(frozen.get("exercises").get(0).get("note").asString()).isEqualTo("Keep the bar close.");

		assign(coach, program, athlete);

		var session = athleteSessions(athlete).get(0);
		assertThat(session.get("title").asString()).isEqualTo("Heavy lower");
		assertThat(session.get("note").asString()).isEqualTo("Long warm-up today.");
		assertThat(session.get("exercises").get(0).get("name").asString()).isEqualTo("Back Squat");
		assertThat(session.get("exercises").get(0).get("note").asString()).isEqualTo("Keep the bar close.");
		var planned = sessions(get(athlete.client(), "/api/v1/athlete/plan")).get(0);
		assertThat(planned.get("title").asString()).isEqualTo("Heavy lower");
		assertThat(planned.get("exercises").get(0).get("note").asString()).isEqualTo("Keep the bar close.");
	}

	@Test
	void aNoteEditedForOneAthleteSurvivesANewVersion() {
		var coach = coach();
		var riley = athleteOf(coach);
		var casey = athleteOf(coach);
		var program = createProgram(coach);
		publish(coach, program, List.of(week(session("Heavy lower", "v1", "v1 cue"), session("Light lower", "v1", "v1 cue"))));
		assign(coach, program, riley, casey);
		var target = sessions(get(riley.client(), "/api/v1/athlete/plan")).get(0);

		var edited = put(coach.client(), "/api/v1/athletes/" + riley.id() + "/plan/sessions/" + target.get("id").asString(),
			session("Heavy lower, knee", "Box squat instead.", "Sit back to the box."));
		assertThat(edited.getStatusCode()).isEqualTo(HttpStatus.OK);

		publish(coach, program, List.of(week(session("Heavy lower", "v2", "v2 cue"), session("Light lower", "v2", "v2 cue"))));

		assertThat(athleteSessions(riley)).extracting(s -> s.get("title").asString(), s -> s.get("note").asString(),
			s -> s.get("exercises").get(0).get("note").asString())
			.containsExactly(tuple("Heavy lower, knee", "Box squat instead.", "Sit back to the box."),
				tuple("Light lower", "v2", "v2 cue"));
		assertThat(athleteSessions(casey)).extracting(s -> s.get("note").asString()).containsExactly("v2", "v2");
	}

	@Test
	void contentSavedBeforeNotesExistedStillOpens() {
		var coach = coach();
		var athlete = athleteOf(coach);
		var program = createProgram(coach);
		publish(coach, program, List.of(week(session(null, null, null))));
		assign(coach, program, athlete);
		// The JSON as it was stored before titles and notes: the fields are absent, not null.
		var oldSession = """
			{"exercises": [{"exerciseId": "%s", "sets": 5, "reps": 5, "restSeconds": 180, "loadType": "KG",
			"loadValue": 100}]}""".formatted(squat());
		var oldPlan = "{\"weeks\": [{\"sessions\": [" + oldSession + "]}]}";
		jdbc.sql("update program set draft = cast(:json as jsonb) where id = :id").param("json", oldPlan)
			.param("id", program).update();
		jdbc.sql("update program_version set content = cast(:json as jsonb) where program_id = :id").param("json", oldPlan)
			.param("id", program).update();
		jdbc.sql("update athlete_plan_session set content = cast(:json as jsonb) where program_id = :id")
			.param("json", oldSession).param("id", program).update();

		var detail = get(coach.client(), "/api/v1/programs/" + program);
		assertThat(detail.getStatusCode()).isEqualTo(HttpStatus.OK);
		var draftSession = detail.getBody().get("draft").get("weeks").get(0).get("sessions").get(0);
		assertThat(draftSession.get("title").isNull()).isTrue();
		assertThat(draftSession.get("exercises").get(0).get("note").isNull()).isTrue();
		assertThat(get(coach.client(), "/api/v1/programs/" + program + "/versions/1").getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(get(coach.client(), "/api/v1/athletes/" + athlete.id() + "/plan").getStatusCode()).isEqualTo(HttpStatus.OK);
		var session = athleteSessions(athlete).get(0);
		assertThat(session.get("title").isNull()).isTrue();
		assertThat(session.get("note").isNull()).isTrue();
		assertThat(session.get("exercises").get(0).get("note").isNull()).isTrue();
		// And it is published again with notes.
		publish(coach, program, List.of(week(session("Heavy lower", null, null))));
		assertThat(athleteSessions(athlete).get(0).get("title").asString()).isEqualTo("Heavy lower");
	}

	@Test
	void aBlankTitleOrNoteIsKeptAsNone() {
		var coach = coach();
		var program = createProgram(coach);

		saveDraft(coach, program, List.of(week(session("  ", " \n ", ""))));

		var draftSession = get(coach.client(), "/api/v1/programs/" + program).getBody().get("draft").get("weeks").get(0)
			.get("sessions").get(0);
		assertThat(draftSession.get("title").isNull()).isTrue();
		assertThat(draftSession.get("note").isNull()).isTrue();
		assertThat(draftSession.get("exercises").get(0).get("note").isNull()).isTrue();
	}

	@Test
	void aTitleOrNoteOverItsLimitAnswers400() {
		var coach = coach();
		var athlete = athleteOf(coach);
		var program = createProgram(coach);
		publish(coach, program, List.of(week(session("ok", "ok", "ok"))));
		assign(coach, program, athlete);
		var target = sessions(get(athlete.client(), "/api/v1/athlete/plan")).get(0);
		var revision = get(coach.client(), "/api/v1/programs/" + program).getBody().get("draft").get("revision").asLong();

		var atLimit = session("t".repeat(80), "n".repeat(1000), "e".repeat(500));
		assertThat(put(coach.client(), "/api/v1/programs/" + program + "/draft",
			Map.of("revision", revision, "weeks", List.of(week(atLimit)))).getStatusCode()).isEqualTo(HttpStatus.OK);

		for (var tooLong : List.of(session("t".repeat(81), null, null), session(null, "n".repeat(1001), null),
				session(null, null, "e".repeat(501)))) {
			var draft = put(coach.client(), "/api/v1/programs/" + program + "/draft",
				Map.of("revision", revision + 1, "weeks", List.of(week(tooLong))));
			assertThat(draft.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
			var edit = put(coach.client(), "/api/v1/athletes/" + athlete.id() + "/plan/sessions/" + target.get("id").asString(),
				tooLong);
			assertThat(edit.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		}
	}

	@Test
	void theCoachNextDoorGets404OnTheNotes() {
		var coach = coach();
		var athlete = athleteOf(coach);
		var program = createProgram(coach);
		publish(coach, program, List.of(week(session("Heavy lower", "Private", "Private"))));
		assign(coach, program, athlete);
		var target = sessions(get(athlete.client(), "/api/v1/athlete/plan")).get(0);
		var otherCoach = coach();

		assertThat(get(otherCoach.client(), "/api/v1/programs/" + program + "/versions/1").getStatusCode())
			.isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(get(otherCoach.client(), "/api/v1/athletes/" + athlete.id() + "/sessions?from=" + TODAY + "&to="
			+ TODAY.plusDays(13)).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(put(otherCoach.client(),
			"/api/v1/athletes/" + athlete.id() + "/plan/sessions/" + target.get("id").asString(),
			session("Mine now", "Mine", "Mine")).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(athleteSessions(athlete).get(0).get("note").asString()).isEqualTo("Private");
	}

	private record UserFixture(UUID id, RestClient client) {
	}

	private UserFixture coach() {
		return signUp("coaches", Role.COACH);
	}

	private UserFixture signUp(String kind, Role role) {
		var response = api.anonymous().post().uri("/api/v1/auth/" + kind)
			.body(Map.of("email", "notes-" + UUID.randomUUID() + "@example.test", "password", "correct horse battery",
				"name", "Sam Fielding"))
			.retrieve().body(JsonNode.class);
		var id = UUID.fromString(jwts.decode(response.get("token").asString()).getSubject());
		return new UserFixture(id, api.as(id, role));
	}

	private UserFixture athleteOf(UserFixture coach) {
		var athlete = signUp("athletes", Role.ATHLETE);
		var request = athlete.client().post().uri("/api/v1/coaches/{id}/subscriptions", coach.id()).retrieve()
			.body(JsonNode.class);
		coach.client().post().uri("/api/v1/coach/subscriptions/{id}/accept", request.get("id").asString()).retrieve()
			.toBodilessEntity();
		return athlete;
	}

	private UUID createProgram(UserFixture coach) {
		var body = post(coach.client(), "/api/v1/programs", Map.of("name", "Block " + UUID.randomUUID())).getBody();
		return UUID.fromString(body.get("id").asString());
	}

	private void saveDraft(UserFixture coach, UUID program, List<Map<String, ?>> weeks) {
		var revision = get(coach.client(), "/api/v1/programs/" + program).getBody().get("draft").get("revision").asLong();
		var saved = put(coach.client(), "/api/v1/programs/" + program + "/draft", Map.of("revision", revision, "weeks", weeks));
		assertThat(saved.getStatusCode()).isEqualTo(HttpStatus.OK);
	}

	private void publish(UserFixture coach, UUID program, List<Map<String, ?>> weeks) {
		saveDraft(coach, program, weeks);
		assertThat(post(coach.client(), "/api/v1/programs/" + program + "/versions", Map.of()).getStatusCode())
			.isEqualTo(HttpStatus.CREATED);
	}

	private void assign(UserFixture coach, UUID program, UserFixture... athletes) {
		var response = post(coach.client(), "/api/v1/programs/" + program + "/assignments",
			Map.of("athleteIds", List.of(athletes).stream().map(UserFixture::id).toList(), "startOn", TODAY.toString()));
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
	}

	private static Map<String, ?> week(Map<String, ?>... sessions) {
		return Map.of("sessions", List.of(sessions));
	}

	/** One session of 5 × 5 squat at 100 kg; a null title or note is left out. */
	private Map<String, ?> session(String title, String note, String exerciseNote) {
		var exercise = new HashMap<String, Object>(Map.of("exerciseId", squat(), "sets", 5, "reps", 5, "restSeconds", 180,
			"loadType", "KG", "loadValue", 100));
		var session = new HashMap<String, Object>(Map.of("exercises", List.of(exercise)));
		if (exerciseNote != null) {
			exercise.put("note", exerciseNote);
		}
		if (title != null) {
			session.put("title", title);
		}
		if (note != null) {
			session.put("note", note);
		}
		return session;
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

	private List<JsonNode> athleteSessions(UserFixture athlete) {
		return sessions(get(athlete.client(), "/api/v1/athlete/sessions?from=" + TODAY + "&to=" + TODAY.plusDays(13)));
	}

	private static List<JsonNode> sessions(ResponseEntity<JsonNode> response) {
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		var sessions = new ArrayList<JsonNode>();
		response.getBody().get("sessions").forEach(sessions::add);
		return sessions;
	}

	private static ResponseEntity<JsonNode> put(RestClient client, String uri, Map<String, ?> body) {
		return client.put().uri(uri).contentType(MediaType.APPLICATION_JSON).body(body).retrieve().toEntity(JsonNode.class);
	}

	private static ResponseEntity<JsonNode> post(RestClient client, String uri, Map<String, ?> body) {
		return client.post().uri(uri).contentType(MediaType.APPLICATION_JSON).body(body).retrieve().toEntity(JsonNode.class);
	}

	private static ResponseEntity<JsonNode> get(RestClient client, String uri) {
		return client.get().uri(uri).retrieve().toEntity(JsonNode.class);
	}

}

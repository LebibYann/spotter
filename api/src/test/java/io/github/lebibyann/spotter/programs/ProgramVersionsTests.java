package io.github.lebibyann.spotter.programs;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.lebibyann.spotter.Api;
import io.github.lebibyann.spotter.IntegrationTest;
import io.github.lebibyann.spotter.shared.security.Role;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

@IntegrationTest
class ProgramVersionsTests {

	@Autowired
	private Api api;

	// Each test plays fresh coaches, so tests sharing the database cannot see each other's programs.
	private final UUID coach = UUID.randomUUID();
	private final UUID otherCoach = UUID.randomUUID();

	@Test
	void aNewProgramIsAnEmptyDraft() {
		var response = coach().post().uri("/api/v1/programs").contentType(MediaType.APPLICATION_JSON)
			.body(Map.of("name", "  Strength Block  ")).retrieve().toEntity(JsonNode.class);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		var id = response.getBody().get("id").asString();
		assertThat(response.getHeaders().getLocation()).hasPath("/api/v1/programs/" + id);
		var program = get(coach(), "/api/v1/programs/" + id).getBody();
		assertThat(program.get("name").asString()).isEqualTo("Strength Block");
		assertThat(program.get("status").asString()).isEqualTo("DRAFT");
		assertThat(program.get("draft").get("revision").asLong()).isZero();
		assertThat(program.get("draft").get("weeks")).isEmpty();
		assertThat(program.get("versions")).isEmpty();
	}

	@Test
	void creatingRejectsAnInvalidName() {
		for (var body : List.of(Map.of("name", " "), Map.of("name", "x".repeat(101)), Map.<String, String>of())) {
			var status = coach().post().uri("/api/v1/programs").contentType(MediaType.APPLICATION_JSON).body(body)
				.retrieve().toBodilessEntity().getStatusCode();
			assertThat(status).isEqualTo(HttpStatus.BAD_REQUEST);
		}
	}

	@Test
	void theListShowsTheCoachsProgramsWithStatusAndLatestVersion() {
		var published = create("Hypertrophy");
		create("Base Phase");
		publish(published);
		saveDraft(published, 0, week(session(exercise(sharedExercise("Deadlift"), "KG", 140))));
		publish(published);
		create(api.as(otherCoach, Role.COACH), "Their Program");

		var list = get(coach(), "/api/v1/programs").getBody();

		assertThat(list.findValuesAsString("name")).containsExactly("Base Phase", "Hypertrophy");
		assertThat(list.get(0).get("status").asString()).isEqualTo("DRAFT");
		assertThat(list.get(0).get("latestVersion").isNull()).isTrue();
		assertThat(list.get(1).get("status").asString()).isEqualTo("PUBLISHED");
		assertThat(list.get(1).get("latestVersion").asInt()).isEqualTo(2);
	}

	@Test
	void replacingTheDraftStoresItAndRaisesTheRevision() {
		var id = create("Squat Cycle");
		var squat = sharedExercise("Back Squat");
		var mine = ownExercise("Pause Squat");
		var weeks = List.of(
			week(session(exercise(squat, "PERCENT_OF_MAX", 75), exercise(mine, "RPE", 8)), session(exercise(squat, "KG", 100))),
			week(session(exercise(squat, "PERCENT_OF_MAX", 80))));

		var response = putDraft(id, Map.of("revision", 0, "weeks", weeks));

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		var revision = response.getBody().get("revision").asLong();
		assertThat(revision).isPositive();
		var draft = get(coach(), "/api/v1/programs/" + id).getBody().get("draft");
		assertThat(draft.get("revision").asLong()).isEqualTo(revision);
		assertThat(draft.get("weeks")).hasSize(2);
		assertThat(draft.get("weeks").get(0).get("sessions")).hasSize(2);
		var first = draft.get("weeks").get(0).get("sessions").get(0).get("exercises").get(1);
		assertThat(first.get("exerciseId").asString()).isEqualTo(mine.toString());
		assertThat(first.get("sets").asInt()).isEqualTo(4);
		assertThat(first.get("reps").asInt()).isEqualTo(5);
		assertThat(first.get("restSeconds").asInt()).isEqualTo(180);
		assertThat(first.get("loadType").asString()).isEqualTo("RPE");
		assertThat(first.get("loadValue").decimalValue()).isEqualByComparingTo("8");
	}

	@Test
	void aStaleRevisionAnswers409AndKeepsTheDraft() {
		var id = create("Peaking");
		var squat = sharedExercise("Back Squat");
		saveDraft(id, 0, week(session(exercise(squat, "KG", 100))));

		var stale = putDraft(id, Map.of("revision", 0, "weeks", List.of(week(session(exercise(squat, "KG", 200))))));

		assertThat(stale.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
		assertThat(stale.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
		var kept = get(coach(), "/api/v1/programs/" + id).getBody().get("draft").get("weeks");
		assertThat(kept.get(0).get("sessions").get(0).get("exercises").get(0).get("loadValue").decimalValue())
			.isEqualByComparingTo("100");
	}

	@Test
	void anInvalidDraftAnswers400() {
		var id = create("Invalid");
		var squat = sharedExercise("Back Squat");
		var valid = exercise(squat, "KG", 100);

		for (var bad : List.of(with(valid, "sets", 0), with(valid, "reps", 0), with(valid, "restSeconds", -1),
				with(valid, "loadType", "POUNDS"), with(valid, "loadValue", 0), exercise(squat, "RPE", 11),
				without(valid, "exerciseId"), without(valid, "loadType"))) {
			assertThat(putDraft(id, Map.of("revision", 0, "weeks", List.of(week(session(bad))))).getStatusCode())
				.as("%s", bad).isEqualTo(HttpStatus.BAD_REQUEST);
		}
		assertThat(putDraft(id, Map.of("weeks", List.of())).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
	}

	@Test
	void anUnknownExerciseOrAnotherCoachsAnswers400() {
		var id = create("Borrowed");
		var theirs = createExercise(api.as(otherCoach, Role.COACH), "Their Lift");

		for (var exerciseId : List.of(UUID.randomUUID(), theirs)) {
			var response = putDraft(id, Map.of("revision", 0, "weeks", List.of(week(session(exercise(exerciseId, "KG", 50))))));
			assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
			assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
		}
		assertThat(get(coach(), "/api/v1/programs/" + id).getBody().get("draft").get("revision").asLong()).isZero();
	}

	@Test
	void publishingFreezesTheDraftAsTheNextVersion() {
		var id = create("Novice");
		var bench = sharedExercise("Bench Press");
		saveDraft(id, 0, week(session(exercise(bench, "KG", 60))));

		var response = coach().post().uri("/api/v1/programs/{id}/versions", id).retrieve().toEntity(JsonNode.class);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		assertThat(response.getHeaders().getLocation()).hasPath("/api/v1/programs/" + id + "/versions/1");
		assertThat(response.getBody().get("number").asInt()).isEqualTo(1);
		var version = get(coach(), "/api/v1/programs/" + id + "/versions/1").getBody();
		assertThat(version.get("weeks").get(0).get("sessions").get(0).get("exercises").get(0).get("exerciseId").asString())
			.isEqualTo(bench.toString());
		assertThat(version.get("publishedAt").isNull()).isFalse();
		var program = get(coach(), "/api/v1/programs/" + id).getBody();
		assertThat(program.get("status").asString()).isEqualTo("PUBLISHED");
		assertThat(program.get("versions").get(0).get("number").asInt()).isEqualTo(1);
	}

	@Test
	void anUnchangedDraftIsPublishedOnce() {
		var id = create("Twice");
		var revision = saveDraft(id, 0, week(session(exercise(sharedExercise("Deadlift"), "KG", 120))));
		publish(id);

		assertThat(publishStatus(coach(), id)).isEqualTo(HttpStatus.CONFLICT);

		saveDraft(id, revision, week(session(exercise(sharedExercise("Deadlift"), "KG", 125))));
		assertThat(publishStatus(coach(), id)).isEqualTo(HttpStatus.CREATED);
		assertThat(get(coach(), "/api/v1/programs/" + id + "/versions/2").getStatusCode()).isEqualTo(HttpStatus.OK);
	}

	@Test
	void aPublishedVersionReadsBackUnchangedAfterTheDraftChanges() {
		var id = create("Frozen");
		var squat = sharedExercise("Back Squat");
		var revision = saveDraft(id, 0, week(session(exercise(squat, "PERCENT_OF_MAX", 70))));
		publish(id);
		var before = get(coach(), "/api/v1/programs/" + id + "/versions/1").getBody();

		saveDraft(id, revision, week(session(exercise(squat, "PERCENT_OF_MAX", 90))), week(session(exercise(squat, "KG", 50))));

		assertThat(get(coach(), "/api/v1/programs/" + id + "/versions/1").getBody()).isEqualTo(before);
	}

	@Test
	void twoSimultaneousPublicationsMakeOneVersionAndOneConflict() throws Exception {
		// Repeated, so that some rounds race inside the database rather than one request after the other.
		for (var round = 0; round < 10; round++) {
			var id = create("Race " + round);
			saveDraft(id, 0, week(session(exercise(sharedExercise("Bench Press"), "KG", 80))));
			var start = new CountDownLatch(1);
			Callable<HttpStatusCode> publication = () -> {
				start.await();
				return publishStatus(coach(), id);
			};

			var statuses = new ArrayList<HttpStatusCode>();
			try (var pool = Executors.newFixedThreadPool(2)) {
				var first = pool.submit(publication);
				var second = pool.submit(publication);
				start.countDown();
				statuses.add(first.get());
				statuses.add(second.get());
			}

			assertThat(statuses).containsExactlyInAnyOrder(HttpStatus.CREATED, HttpStatus.CONFLICT);
			assertThat(get(coach(), "/api/v1/programs/" + id).getBody().get("versions")).hasSize(1);
		}
	}

	@Test
	void noEndpointChangesAVersion() {
		var id = create("Read Only");
		publish(id);

		for (var method : List.of(HttpMethod.PUT, HttpMethod.PATCH, HttpMethod.DELETE)) {
			var status = coach().method(method).uri("/api/v1/programs/{id}/versions/1", id)
				.contentType(MediaType.APPLICATION_JSON).body(Map.of("weeks", List.of())).retrieve().toBodilessEntity()
				.getStatusCode();
			assertThat(status).as("%s", method).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);
		}
	}

	@Test
	void anUnknownProgramOrVersionAnswers404() {
		var id = create("Lonely");

		assertThat(get(coach(), "/api/v1/programs/" + UUID.randomUUID()).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(get(coach(), "/api/v1/programs/" + id + "/versions/1").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
	}

	@Test
	void anotherCoachsProgramAnswers404OnEveryEndpoint() {
		var id = create("Private");
		var revision = saveDraft(id, 0, week(session(exercise(sharedExercise("Deadlift"), "KG", 100))));
		publish(id);
		var stranger = api.as(otherCoach, Role.COACH);

		assertThat(get(stranger, "/api/v1/programs/" + id).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(get(stranger, "/api/v1/programs/" + id + "/versions/1").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(stranger.put().uri("/api/v1/programs/{id}/draft", id).contentType(MediaType.APPLICATION_JSON)
			.body(Map.of("revision", revision, "weeks", List.of())).retrieve().toBodilessEntity().getStatusCode())
			.isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(publishStatus(stranger, id)).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(get(stranger, "/api/v1/programs").getBody().findValuesAsString("id")).doesNotContain(id.toString());
		assertThat(get(coach(), "/api/v1/programs/" + id).getBody().get("versions")).hasSize(1);
	}

	@Test
	void onlyACoachReachesPrograms() {
		var id = create("Coach Only");
		var athlete = api.as(UUID.randomUUID(), Role.ATHLETE);

		assertThat(get(athlete, "/api/v1/programs").getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
		assertThat(get(athlete, "/api/v1/programs/" + id).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
		assertThat(publishStatus(athlete, id)).isEqualTo(HttpStatus.FORBIDDEN);
		assertThat(get(api.anonymous(), "/api/v1/programs").getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
	}

	private RestClient coach() {
		return api.as(coach, Role.COACH);
	}

	private UUID create(String name) {
		return create(coach(), name);
	}

	private static UUID create(RestClient client, String name) {
		var body = client.post().uri("/api/v1/programs").contentType(MediaType.APPLICATION_JSON)
			.body(Map.of("name", name)).retrieve().body(JsonNode.class);
		return UUID.fromString(body.get("id").asString());
	}

	private ResponseEntity<JsonNode> putDraft(UUID id, Map<String, ?> body) {
		return coach().put().uri("/api/v1/programs/{id}/draft", id).contentType(MediaType.APPLICATION_JSON).body(body)
			.retrieve().toEntity(JsonNode.class);
	}

	/** Saves the draft and answers its new revision. */
	@SafeVarargs
	private long saveDraft(UUID id, long revision, Map<String, ?>... weeks) {
		var response = putDraft(id, Map.of("revision", revision, "weeks", List.of(weeks)));
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		return response.getBody().get("revision").asLong();
	}

	private void publish(UUID id) {
		assertThat(publishStatus(coach(), id)).isEqualTo(HttpStatus.CREATED);
	}

	private static HttpStatusCode publishStatus(RestClient client, UUID id) {
		return client.post().uri("/api/v1/programs/{id}/versions", id).retrieve().toBodilessEntity().getStatusCode();
	}

	private static ResponseEntity<JsonNode> get(RestClient client, String uri) {
		return client.get().uri(uri).retrieve().toEntity(JsonNode.class);
	}

	private UUID sharedExercise(String name) {
		var list = coach().get().uri("/api/v1/exercises?query={q}", name).retrieve().body(JsonNode.class);
		for (var exercise : list) {
			if (exercise.get("name").asString().equals(name)) {
				return UUID.fromString(exercise.get("id").asString());
			}
		}
		throw new IllegalStateException("No shared exercise named " + name);
	}

	private UUID ownExercise(String name) {
		return createExercise(coach(), name);
	}

	private static UUID createExercise(RestClient client, String name) {
		var body = client.post().uri("/api/v1/exercises").contentType(MediaType.APPLICATION_JSON)
			.body(Map.of("name", name, "type", "WEIGHTED")).retrieve().body(JsonNode.class);
		return UUID.fromString(body.get("id").asString());
	}

	@SafeVarargs
	private static Map<String, ?> week(Map<String, ?>... sessions) {
		return Map.of("sessions", List.of(sessions));
	}

	@SafeVarargs
	private static Map<String, ?> session(Map<String, ?>... exercises) {
		return Map.of("exercises", List.of(exercises));
	}

	private static Map<String, ?> exercise(UUID exerciseId, String loadType, Number loadValue) {
		return Map.of("exerciseId", exerciseId, "sets", 4, "reps", 5, "restSeconds", 180, "loadType", loadType,
			"loadValue", loadValue);
	}

	private static Map<String, ?> with(Map<String, ?> exercise, String field, Object value) {
		var copy = new HashMap<String, Object>(exercise);
		copy.put(field, value);
		return copy;
	}

	private static Map<String, ?> without(Map<String, ?> exercise, String field) {
		var copy = new HashMap<String, Object>(exercise);
		copy.remove(field);
		return copy;
	}

}

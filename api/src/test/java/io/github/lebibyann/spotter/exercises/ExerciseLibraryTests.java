package io.github.lebibyann.spotter.exercises;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.lebibyann.spotter.Api;
import io.github.lebibyann.spotter.IntegrationTest;
import io.github.lebibyann.spotter.shared.security.Role;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

@IntegrationTest
class ExerciseLibraryTests {

	private static final ParameterizedTypeReference<List<Map<String, Object>>> LIST = new ParameterizedTypeReference<>() { };

	@Autowired
	private Api api;

	@Autowired
	private ExerciseCatalog catalog;

	// Each test plays fresh coaches, so tests sharing the database cannot see each other's exercises.
	private final UUID coach = UUID.randomUUID();
	private final UUID otherCoach = UUID.randomUUID();
	private final UUID athlete = UUID.randomUUID();

	@Test
	void aCoachSeesTheSharedLibrarySortedByName() {
		var names = names(list(api.as(coach, Role.COACH), ""));

		assertThat(names).hasSizeGreaterThanOrEqualTo(15).contains("Back Squat", "Bench Press", "Deadlift", "Plank");
		assertThat(names).isSortedAccordingTo(String.CASE_INSENSITIVE_ORDER);
	}

	@Test
	void theListIsTheSharedLibraryPlusTheCallersOwn() {
		create(api.as(coach, Role.COACH), "Zercher Squat", "WEIGHTED");
		create(api.as(otherCoach, Role.COACH), "Tempo Squat", "WEIGHTED");

		var exercises = list(api.as(coach, Role.COACH), "squat");

		assertThat(names(exercises)).contains("Back Squat", "Front Squat", "Zercher Squat").doesNotContain("Tempo Squat");
		assertThat(exercises).filteredOn(e -> e.get("name").equals("Zercher Squat"))
			.singleElement().satisfies(e -> assertThat(e).containsEntry("type", "WEIGHTED").containsEntry("shared", false));
		assertThat(exercises).filteredOn(e -> e.get("name").equals("Back Squat"))
			.singleElement().satisfies(e -> assertThat(e).containsEntry("shared", true));
	}

	@Test
	void theQueryMatchesAnyPartOfTheNameIgnoringCase() {
		assertThat(names(list(api.as(coach, Role.COACH), "PRESS"))).contains("Bench Press", "Overhead Press")
			.allMatch(name -> name.toLowerCase().contains("press"));
	}

	@Test
	void theQueryTreatsWildcardsAsText() {
		create(api.as(coach, Role.COACH), "100% Effort Sprint", "TIMED");

		assertThat(names(list(api.as(coach, Role.COACH), "%"))).containsExactly("100% Effort Sprint");
		assertThat(names(list(api.as(coach, Role.COACH), "_"))).isEmpty();
	}

	@Test
	void anAthleteReadsTheSharedLibraryOnly() {
		create(api.as(coach, Role.COACH), "Coach Only Row", "WEIGHTED");

		var response = api.as(athlete, Role.ATHLETE).get().uri("/api/v1/exercises").retrieve().toEntity(LIST);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(names(response.getBody())).contains("Deadlift").doesNotContain("Coach Only Row");
	}

	@Test
	void listingNeedsAToken() {
		var response = api.anonymous().get().uri("/api/v1/exercises").retrieve().toBodilessEntity();

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
	}

	@Test
	void creatingAnswers201WithTheId() {
		var response = api.as(coach, Role.COACH).post().uri("/api/v1/exercises")
			.contentType(MediaType.APPLICATION_JSON).body(Map.of("name", "Nordic Curl", "type", "BODYWEIGHT"))
			.retrieve().toEntity(Map.class);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		var id = UUID.fromString((String) response.getBody().get("id"));
		assertThat(response.getHeaders().getLocation()).hasPath("/api/v1/exercises/" + id);
		assertThat(catalog.find(Set.of(id))).containsEntry(id, new ExerciseView(id, "Nordic Curl", ExerciseType.BODYWEIGHT));
	}

	@Test
	void creatingRejectsAnInvalidBody() {
		var coachApi = api.as(coach, Role.COACH);

		assertThat(postStatus(coachApi, Map.of("name", " ", "type", "TIMED"))).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(postStatus(coachApi, Map.of("name", "Hop"))).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(postStatus(coachApi, Map.of("name", "Hop", "type", "CARDIO"))).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(postStatus(coachApi, Map.of("name", "x".repeat(101), "type", "TIMED"))).isEqualTo(HttpStatus.BAD_REQUEST);
	}

	@Test
	void anInvalidBodyNamesTheInvalidFields() {
		var coachApi = api.as(coach, Role.COACH);
		var id = create(coachApi, "Bear Crawl", "TIMED");

		var created = coachApi.post().uri("/api/v1/exercises").contentType(MediaType.APPLICATION_JSON)
			.body(Map.of("name", " ")).retrieve().toEntity(JsonNode.class);
		var updated = coachApi.put().uri("/api/v1/exercises/{id}", id).contentType(MediaType.APPLICATION_JSON)
			.body(Map.of("name", "x".repeat(101), "type", "TIMED")).retrieve().toEntity(JsonNode.class);

		assertThat(created.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(created.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(created.getBody().get("errors").findValuesAsString("field")).containsOnly("name", "type");
		assertThat(updated.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(updated.getBody().get("errors").findValuesAsString("field")).containsOnly("name");
	}

	@Test
	void anAthleteCannotCreate() {
		assertThat(postStatus(api.as(athlete, Role.ATHLETE), Map.of("name", "Hop", "type", "BODYWEIGHT")))
			.isEqualTo(HttpStatus.FORBIDDEN);
	}

	@Test
	void aCoachUpdatesTheirOwnExercise() {
		var id = create(api.as(coach, Role.COACH), "Ring Row", "BODYWEIGHT");

		var response = put(api.as(coach, Role.COACH), id, Map.of("name", "Weighted Ring Row", "type", "WEIGHTED"));

		assertThat(response).isEqualTo(HttpStatus.OK);
		assertThat(catalog.find(Set.of(id))).containsEntry(id, new ExerciseView(id, "Weighted Ring Row", ExerciseType.WEIGHTED));
	}

	@Test
	void updatingAnotherCoachsOrASharedExerciseAnswers404() {
		var theirs = create(api.as(otherCoach, Role.COACH), "Their Row", "WEIGHTED");
		var body = Map.of("name", "Mine Now", "type", "WEIGHTED");

		assertThat(put(api.as(coach, Role.COACH), theirs, body)).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(put(api.as(coach, Role.COACH), sharedId("Deadlift"), body)).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(put(api.as(coach, Role.COACH), UUID.randomUUID(), body)).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(catalog.find(Set.of(theirs)).get(theirs).name()).isEqualTo("Their Row");
	}

	@Test
	void anAthleteCannotUpdate() {
		var id = create(api.as(coach, Role.COACH), "Kettlebell Swing", "WEIGHTED");

		assertThat(put(api.as(athlete, Role.ATHLETE), id, Map.of("name", "Swing", "type", "WEIGHTED")))
			.isEqualTo(HttpStatus.FORBIDDEN);
	}

	@Test
	void aCoachDeletesTheirOwnExercise() {
		var id = create(api.as(coach, Role.COACH), "Box Jump", "BODYWEIGHT");

		assertThat(delete(api.as(coach, Role.COACH), id)).isEqualTo(HttpStatus.NO_CONTENT);
		assertThat(catalog.find(Set.of(id))).isEmpty();
		assertThat(delete(api.as(coach, Role.COACH), id)).isEqualTo(HttpStatus.NOT_FOUND);
	}

	@Test
	void deletingAnotherCoachsOrASharedExerciseAnswers404() {
		var theirs = create(api.as(otherCoach, Role.COACH), "Their Jump", "BODYWEIGHT");
		var shared = sharedId("Plank");

		assertThat(delete(api.as(coach, Role.COACH), theirs)).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(delete(api.as(coach, Role.COACH), shared)).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(catalog.find(Set.of(theirs, shared))).containsOnlyKeys(theirs, shared);
	}

	@Test
	void anAthleteCannotDelete() {
		var id = create(api.as(coach, Role.COACH), "Sled Push", "TIMED");

		assertThat(delete(api.as(athlete, Role.ATHLETE), id)).isEqualTo(HttpStatus.FORBIDDEN);
	}

	@Test
	void theCatalogSaysWhichExercisesACoachCanUse() {
		var mine = create(api.as(coach, Role.COACH), "My Carry", "TIMED");
		var theirs = create(api.as(otherCoach, Role.COACH), "Their Carry", "TIMED");
		var shared = sharedId("Pull-Up");

		assertThat(catalog.allVisibleTo(coach, Set.of(mine, shared))).isTrue();
		assertThat(catalog.allVisibleTo(coach, Set.of())).isTrue();
		assertThat(catalog.allVisibleTo(coach, Set.of(mine, theirs))).isFalse();
		assertThat(catalog.allVisibleTo(coach, Set.of(shared, UUID.randomUUID()))).isFalse();
	}

	@Test
	void theCatalogFindsExercisesById() {
		var shared = sharedId("Plank");
		var unknown = UUID.randomUUID();

		assertThat(catalog.find(Set.of(shared, unknown)))
			.containsOnly(Map.entry(shared, new ExerciseView(shared, "Plank", ExerciseType.TIMED)));
		assertThat(catalog.find(Set.of())).isEmpty();
	}

	private List<Map<String, Object>> list(RestClient client, String query) {
		return client.get().uri("/api/v1/exercises?query={q}", query).retrieve().body(LIST);
	}

	private static List<String> names(List<Map<String, Object>> exercises) {
		return exercises.stream().map(e -> (String) e.get("name")).toList();
	}

	private UUID sharedId(String name) {
		return list(api.as(coach, Role.COACH), name).stream()
			.filter(e -> e.get("name").equals(name)).map(e -> UUID.fromString((String) e.get("id")))
			.findFirst().orElseThrow();
	}

	private static UUID create(RestClient client, String name, String type) {
		var body = client.post().uri("/api/v1/exercises").contentType(MediaType.APPLICATION_JSON)
			.body(Map.of("name", name, "type", type)).retrieve().body(Map.class);
		return UUID.fromString((String) body.get("id"));
	}

	private static HttpStatus postStatus(RestClient client, Map<String, String> body) {
		return (HttpStatus) client.post().uri("/api/v1/exercises").contentType(MediaType.APPLICATION_JSON).body(body)
			.retrieve().toBodilessEntity().getStatusCode();
	}

	private static HttpStatus put(RestClient client, UUID id, Map<String, String> body) {
		return (HttpStatus) client.put().uri("/api/v1/exercises/{id}", id).contentType(MediaType.APPLICATION_JSON)
			.body(body).retrieve().toBodilessEntity().getStatusCode();
	}

	private static HttpStatus delete(RestClient client, UUID id) {
		return (HttpStatus) client.delete().uri("/api/v1/exercises/{id}", id).retrieve().toBodilessEntity()
			.getStatusCode();
	}

}

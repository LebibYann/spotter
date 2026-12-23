package io.github.lebibyann.spotter.journal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.github.lebibyann.spotter.Api;
import io.github.lebibyann.spotter.IntegrationTest;
import io.github.lebibyann.spotter.shared.security.Role;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;

@IntegrationTest
class MaxesTests {

	private static final ParameterizedTypeReference<List<Map<String, Object>>> LIST = new ParameterizedTypeReference<>() {
	};
	private static final LocalDate MONDAY = LocalDate.of(2026, 12, 7);

	@Autowired
	private Api api;

	@Autowired
	private Maxes maxes;

	// Each test uses fresh ids, so tests sharing the database never see each other's maxes.
	private final UUID athlete = UUID.randomUUID();
	private final UUID squat = UUID.randomUUID();
	private final UUID bench = UUID.randomUUID();

	@Test
	void anAthleteRecordsATestedMax() {
		var response = record(athlete, squat, "140.5", MONDAY);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		assertThat(response.getHeaders().getLocation()).hasPath("/api/v1/athlete/maxes/" + squat);
		assertThat(response.getBody()).containsEntry("exerciseId", squat.toString())
			.containsEntry("kg", 140.5).containsEntry("on", "2026-12-07").containsEntry("source", "TESTED");
		assertThat(maxes.current(athlete, squat)).hasValueSatisfying(kg -> assertThat(kg).isEqualByComparingTo("140.5"));
	}

	@Test
	void theListShowsTheCurrentMaxPerExercise() {
		record(athlete, squat, "140", MONDAY);
		record(athlete, squat, "135", MONDAY.plusDays(7));
		record(athlete, bench, "100", MONDAY);

		var current = asAthlete(athlete).get().uri("/api/v1/athlete/maxes").retrieve().toEntity(LIST);

		assertThat(current.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(current.getBody()).extracting(max -> max.get("exerciseId"), max -> max.get("kg"))
			.containsExactlyInAnyOrder(
				tuple(squat.toString(), 135.0),
				tuple(bench.toString(), 100.0));
	}

	@Test
	void theHistoryListsEveryMaxOfAnExerciseNewestFirst() {
		record(athlete, squat, "140", MONDAY);
		record(athlete, squat, "145", MONDAY.plusDays(7));
		record(athlete, bench, "100", MONDAY);
		maxes.considerSet(athlete, UUID.randomUUID(), squat, new BigDecimal("140"), 5, MONDAY.plusDays(10));

		var history = asAthlete(athlete).get().uri("/api/v1/athlete/maxes/{id}", squat).retrieve().toEntity(LIST);

		assertThat(history.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(history.getBody()).extracting(max -> max.get("kg"), max -> max.get("source"))
			.containsExactly(
				tuple(163.33, "ESTIMATED"),
				tuple(145.0, "TESTED"),
				tuple(140.0, "TESTED"));
	}

	@Test
	void aSetRecordsAnEstimateOnlyWhenItExceedsTheMax() {
		record(athlete, squat, "80", MONDAY);

		maxes.considerSet(athlete, UUID.randomUUID(), squat, new BigDecimal("60"), 10, MONDAY.plusDays(1));
		assertThat(maxes.current(athlete, squat)).hasValueSatisfying(kg -> assertThat(kg).isEqualByComparingTo("80"));
		maxes.considerSet(athlete, UUID.randomUUID(), squat, new BigDecimal("80"), 11, MONDAY.plusDays(2));
		assertThat(maxes.current(athlete, squat)).hasValueSatisfying(kg -> assertThat(kg).isEqualByComparingTo("80"));
		maxes.considerSet(athlete, UUID.randomUUID(), squat, new BigDecimal("75"), 3, MONDAY.plusDays(3));
		assertThat(maxes.current(athlete, squat)).hasValueSatisfying(kg -> assertThat(kg).isEqualByComparingTo("82.5"));

		var history = asAthlete(athlete).get().uri("/api/v1/athlete/maxes/{id}", squat).retrieve().toEntity(LIST);
		assertThat(history.getBody()).hasSize(2);
	}

	@Test
	void aLaterTestReplacesAHigherEstimate() {
		maxes.considerSet(athlete, UUID.randomUUID(), squat, new BigDecimal("100"), 5, MONDAY);
		record(athlete, squat, "110", MONDAY.plusDays(1));

		assertThat(maxes.current(athlete, squat)).hasValueSatisfying(kg -> assertThat(kg).isEqualByComparingTo("110"));
	}

	@Test
	void anAthleteWithoutAMaxHasNone() {
		assertThat(maxes.current(athlete, squat)).isEmpty();
	}

	@Test
	void anInvalidMaxIsRefusedAsProblemDetails() {
		var response = asAthlete(athlete).post().uri("/api/v1/athlete/maxes").contentType(MediaType.APPLICATION_JSON)
			.body(Map.of("exerciseId", squat.toString(), "kg", -5, "testedOn", "2026-12-07"))
			.retrieve().toEntity(String.class);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(maxes.current(athlete, squat)).isEmpty();
	}

	@Test
	void anAthleteNeverSeesAnotherAthletesMaxes() {
		var other = UUID.randomUUID();
		record(other, squat, "200", MONDAY);

		var current = asAthlete(athlete).get().uri("/api/v1/athlete/maxes").retrieve().toEntity(LIST);
		var history = asAthlete(athlete).get().uri("/api/v1/athlete/maxes/{id}", squat).retrieve().toEntity(LIST);

		assertThat(current.getBody()).isEmpty();
		assertThat(history.getBody()).isEmpty();
		assertThat(maxes.current(athlete, squat)).isEmpty();
	}

	@Test
	void aCoachGetsNotFoundOnEveryMaxEndpoint() {
		RestClient coach = api.as(UUID.randomUUID(), Role.COACH);
		record(athlete, squat, "140", MONDAY);

		var post = coach.post().uri("/api/v1/athlete/maxes").contentType(MediaType.APPLICATION_JSON)
			.body(body(squat, "140", MONDAY)).retrieve().toBodilessEntity();
		var list = coach.get().uri("/api/v1/athlete/maxes").retrieve().toBodilessEntity();
		var history = coach.get().uri("/api/v1/athlete/maxes/{id}", squat).retrieve().toBodilessEntity();

		assertThat(List.of(post.getStatusCode(), list.getStatusCode(), history.getStatusCode()))
			.containsOnly(HttpStatus.NOT_FOUND);
	}

	@Test
	void anAnonymousCallerIsRefused() {
		var response = api.anonymous().get().uri("/api/v1/athlete/maxes").retrieve().toBodilessEntity();

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
	}

	private ResponseEntity<Map<String, Object>> record(UUID who, UUID exercise, String kg, LocalDate on) {
		return asAthlete(who).post().uri("/api/v1/athlete/maxes").contentType(MediaType.APPLICATION_JSON)
			.body(body(exercise, kg, on)).retrieve().toEntity(new ParameterizedTypeReference<>() {
			});
	}

	private RestClient asAthlete(UUID who) {
		return api.as(who, Role.ATHLETE);
	}

	private static Map<String, Object> body(UUID exercise, String kg, LocalDate on) {
		return Map.of("exerciseId", exercise.toString(), "kg", new BigDecimal(kg), "testedOn", on.toString());
	}

}

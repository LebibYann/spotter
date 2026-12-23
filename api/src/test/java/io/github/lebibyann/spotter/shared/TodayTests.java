package io.github.lebibyann.spotter.shared;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.lebibyann.spotter.Api;
import io.github.lebibyann.spotter.IntegrationTest;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;

/** Every module reads today from the API's clock, so its zone decides the day for all of them (D44). */
@IntegrationTest
class TodayTests {

	@Autowired
	private Api api;

	@Autowired
	private Clock clock;

	@ParameterizedTest(name = "at {0} it is {1}")
	@CsvSource({
		// Winter, UTC+1: 22:30 UTC is 23:30 in Paris, 23:30 UTC is 00:30 the next day.
		"2026-12-23T22:30:00Z, 2026-12-23",
		"2026-12-23T23:30:00Z, 2026-12-24",
		// Summer, UTC+2: 21:30 UTC is 23:30 in Paris, 22:30 and 23:30 UTC are past midnight.
		"2026-07-14T21:30:00Z, 2026-07-14",
		"2026-07-14T22:30:00Z, 2026-07-15",
		"2026-07-14T23:30:00Z, 2026-07-15",
	})
	void todayIsTheDateInParis(Instant now, LocalDate today) {
		var fixed = Clock.fixed(now, clock.getZone());

		assertThat(LocalDate.now(fixed)).isEqualTo(today);
	}

	@Test
	void anyoneReadsTheDateTheApiCallsToday() {
		var before = LocalDate.now(clock);
		var response = api.anonymous().get().uri("/api/v1/today").retrieve().toEntity(JsonNode.class);
		var after = LocalDate.now(clock);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(LocalDate.parse(response.getBody().get("date").asString())).isBetween(before, after);
		assertThat(response.getBody().get("zone").asString()).isEqualTo(ZoneId.of("Europe/Paris").getId());
	}
}

package io.github.lebibyann.spotter.identity;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.lebibyann.spotter.Api;
import io.github.lebibyann.spotter.IntegrationTest;
import io.github.lebibyann.spotter.shared.security.Role;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

@IntegrationTest
class CoachDirectoryTests {

	@Autowired
	private Api api;

	@Autowired
	private JwtDecoder jwts;

	@Autowired
	private JdbcTemplate jdbc;

	// The tests share one database, so each one searches for a word only its own coaches carry.
	private final String marker = "z" + UUID.randomUUID().toString().replace("-", "");

	@Test
	void aSearchByNameFindsCoachesWhateverTheLetterCase() {
		var reader = reader();
		var jordan = coach("Jordan " + marker.toUpperCase());
		coach("Sam Reyes");

		var page = search(reader, "query=" + marker.substring(0, 12));

		assertThat(ids(page)).containsExactly(jordan.id().toString());
		assertThat(page.get("items").get(0).get("name").asString()).isEqualTo("Jordan " + marker.toUpperCase());
	}

	@Test
	void aSearchBySportFindsCoachesWhoListIt() {
		var reader = reader();
		var rower = coach("Rower " + marker);
		var climber = coach("Climber " + marker);
		save(rower, "Rows.", List.of("Rowing " + marker));
		save(climber, "Climbs.", List.of("Climbing"));

		var byQuery = search(reader, "query=rowing " + marker);
		var bySport = search(reader, "sport=ROWING " + marker);
		var both = search(reader, "query=" + marker + "&sport=Climbing");

		assertThat(ids(byQuery)).containsExactly(rower.id().toString());
		assertThat(ids(bySport)).containsExactly(rower.id().toString());
		assertThat(ids(both)).containsExactly(climber.id().toString());
	}

	@Test
	void theSportFilterMatchesAWholeSportNotAPart() {
		var reader = reader();
		var coach = coach("Coach " + marker);
		save(coach, "", List.of("Powerlifting " + marker));

		var part = search(reader, "sport=Power");

		assertThat(ids(part)).doesNotContain(coach.id().toString());
	}

	@Test
	void aCoachWhoNeverSavedAProfileIsListedByName() {
		var coach = coach("Quiet " + marker);

		var page = search(reader(), "query=" + marker);

		assertThat(ids(page)).containsExactly(coach.id().toString());
		var item = page.get("items").get(0);
		assertThat(item.get("bio").asString()).isEmpty();
		assertThat(item.get("sports")).isEmpty();
	}

	@Test
	void searchWildcardsAreLiteralText() {
		coach("Coach " + marker);

		assertThat(ids(search(reader(), "query=%"))).isEmpty();
		assertThat(ids(search(reader(), "query=_"))).isEmpty();
	}

	@Test
	void theDirectoryListsCoachesOnly() {
		var athleteId = UUID.randomUUID();
		jdbc.update("insert into account (id, email, password_hash, name, role) values (?, ?, 'x', ?, 'ATHLETE')",
			athleteId, "athlete-" + athleteId + "@example.test", "Athlete " + marker);
		var coach = coach("Coach " + marker);

		var page = search(reader(), "query=" + marker);

		assertThat(ids(page)).containsExactly(coach.id().toString());
	}

	@Test
	void resultsArePagedAndSortedByName() {
		var reader = reader();
		coach("Charlie " + marker);
		coach("alice " + marker);
		coach("Bob " + marker);

		var first = search(reader, "query=" + marker + "&size=2");
		var second = search(reader, "query=" + marker + "&size=2&page=1");

		assertThat(names(first)).containsExactly("alice " + marker, "Bob " + marker);
		assertThat(names(second)).containsExactly("Charlie " + marker);
		assertThat(first.get("total").asLong()).isEqualTo(3);
		assertThat(first.get("page").asInt()).isZero();
		assertThat(first.get("size").asInt()).isEqualTo(2);
		assertThat(second.get("page").asInt()).isEqualTo(1);
	}

	@Test
	void aPageBeyondTheLastIsEmpty() {
		coach("Coach " + marker);

		var page = search(reader(), "query=" + marker + "&page=5");

		assertThat(page.get("items")).isEmpty();
		assertThat(page.get("total").asLong()).isEqualTo(1);
	}

	@ParameterizedTest
	@ValueSource(strings = { "page=-1", "size=0", "size=51" })
	void anInvalidPageIsRefused(String parameters) {
		var response = reader().get().uri("/api/v1/coaches?" + parameters).retrieve().toEntity(JsonNode.class);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
	}

	@Test
	void eachCoachShowsWhetherTheyTakeSubscriptionsNow() {
		var open = coach("Open " + marker);
		var closed = coach("Closed " + marker);
		var capped = coach("Capped " + marker);
		saveSettings(closed, Map.of("acceptsSubscriptions", false, "autoAccept", false, "acceptsExternalReviews", false));
		saveSettings(capped, Map.of("maxAthletes", 1, "acceptsSubscriptions", true, "autoAccept", false, "acceptsExternalReviews", false));

		var page = search(reader(), "query=" + marker);

		var takes = new HashMap<String, Boolean>();
		page.get("items").forEach(item -> takes.put(item.get("id").asString(), item.get("takesSubscriptions").asBoolean()));
		// Nobody can subscribe yet, so a coach with room under a maximum of 1 takes subscriptions.
		assertThat(takes).containsEntry(open.id().toString(), true)
			.containsEntry(closed.id().toString(), false)
			.containsEntry(capped.id().toString(), true);
	}

	@Test
	void anAthleteCanSearchAndReadAProfile() {
		var coach = coach("Coach " + marker);
		save(coach, "My bio.", List.of("Rowing"));
		var athlete = api.as(UUID.randomUUID(), Role.ATHLETE);

		var page = search(athlete, "query=" + marker);
		var profile = athlete.get().uri("/api/v1/coaches/{id}", coach.id()).retrieve().toEntity(JsonNode.class);

		assertThat(ids(page)).containsExactly(coach.id().toString());
		assertThat(profile.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(profile.getBody().get("id").asString()).isEqualTo(coach.id().toString());
		assertThat(profile.getBody().get("name").asString()).isEqualTo("Coach " + marker);
		assertThat(profile.getBody().get("bio").asString()).isEqualTo("My bio.");
		assertThat(profile.getBody().get("sports").get(0).asString()).isEqualTo("Rowing");
		assertThat(profile.getBody().get("takesSubscriptions").asBoolean()).isTrue();
	}

	@Test
	void anUnknownIdAndANonCoachAnswer404() {
		var athleteId = UUID.randomUUID();
		jdbc.update("insert into account (id, email, password_hash, name, role) values (?, ?, 'x', ?, 'ATHLETE')",
			athleteId, "athlete-" + athleteId + "@example.test", "Athlete " + marker);

		var unknown = reader().get().uri("/api/v1/coaches/{id}", UUID.randomUUID()).retrieve().toEntity(JsonNode.class);
		var athlete = reader().get().uri("/api/v1/coaches/{id}", athleteId).retrieve().toEntity(JsonNode.class);

		assertThat(unknown.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(unknown.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(athlete.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(athlete.getBody()).isEqualTo(unknown.getBody());
	}

	@Test
	void aRealAthleteNeverSeesADemoCoach() {
		var real = coach("Real " + marker);
		var demo = coach("Demo " + marker);
		markDemo(demo.id());
		var athlete = AthleteFixture.signUp(api, jwts, "Athlete " + marker).client();

		var page = search(athlete, "query=" + marker);
		var profile = athlete.get().uri("/api/v1/coaches/{id}", demo.id()).retrieve().toEntity(JsonNode.class);

		assertThat(ids(page)).containsExactly(real.id().toString());
		assertThat(page.get("total").asLong()).isEqualTo(1);
		assertThat(profile.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
	}

	@Test
	void theDemoAthleteSeesDemoCoachesOnly() {
		var real = coach("Real " + marker);
		var demo = coach("Demo " + marker);
		markDemo(demo.id());
		var athlete = AthleteFixture.signUp(api, jwts, "Athlete " + marker);
		markDemo(athlete.id());

		var page = search(athlete.client(), "query=" + marker);
		var demoProfile = athlete.client().get().uri("/api/v1/coaches/{id}", demo.id()).retrieve().toEntity(JsonNode.class);
		var realProfile = athlete.client().get().uri("/api/v1/coaches/{id}", real.id()).retrieve().toEntity(JsonNode.class);

		assertThat(ids(page)).containsExactly(demo.id().toString());
		assertThat(page.get("total").asLong()).isEqualTo(1);
		assertThat(demoProfile.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(realProfile.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
	}

	private void markDemo(UUID accountId) {
		jdbc.update("update account set demo = true where id = ?", accountId);
	}

	@Test
	void theDirectoryRefusesACallerWithoutAToken() {
		var list = api.anonymous().get().uri("/api/v1/coaches").retrieve().toBodilessEntity();
		var one = api.anonymous().get().uri("/api/v1/coaches/{id}", UUID.randomUUID()).retrieve().toBodilessEntity();

		assertThat(list.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
		assertThat(one.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
	}

	private RestClient reader() {
		return api.as(UUID.randomUUID(), Role.ATHLETE);
	}

	private CoachFixture coach(String name) {
		return CoachFixture.signUp(api, jwts, name);
	}

	private static void save(CoachFixture coach, String bio, List<String> sports) {
		var response = coach.client().put().uri("/api/v1/coach/profile")
			.body(Map.of("bio", bio, "sports", sports)).retrieve().toBodilessEntity();
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
	}

	private static void saveSettings(CoachFixture coach, Map<String, Object> settings) {
		var response = coach.client().put().uri("/api/v1/coach/settings").body(settings).retrieve().toBodilessEntity();
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
	}

	/** @param parameters {@code name=value} pairs joined by {@code &}; a value is sent as literal text */
	private static JsonNode search(RestClient client, String parameters) {
		var values = new HashMap<String, Object>();
		for (var pair : parameters.split("&")) {
			values.put(pair.substring(0, pair.indexOf('=')), pair.substring(pair.indexOf('=') + 1));
		}
		var response = client.get().uri(uri -> {
			values.keySet().forEach(name -> uri.queryParam(name, "{" + name + "}"));
			return uri.path("/api/v1/coaches").build(values);
		}).retrieve().toEntity(JsonNode.class);
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		return response.getBody();
	}

	private static List<String> ids(JsonNode page) {
		return page.get("items").valueStream().map(item -> item.get("id").asString()).toList();
	}

	private static List<String> names(JsonNode page) {
		return page.get("items").valueStream().map(item -> item.get("name").asString()).toList();
	}

}

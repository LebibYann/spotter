package io.github.lebibyann.spotter.identity;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.lebibyann.spotter.Api;
import io.github.lebibyann.spotter.IntegrationTest;
import io.github.lebibyann.spotter.PublishedEvents;
import io.github.lebibyann.spotter.shared.security.Role;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

/** An athlete requests a subscription, the coach accepts or declines, and either side ends it (D30). */
@IntegrationTest
class SubscriptionTests {

	@Autowired
	private Api api;

	@Autowired
	private JwtDecoder jwts;

	@Autowired
	private Roster roster;

	@Autowired
	private PublishedEvents events;

	@Test
	void aRequestIsPendingUntilTheCoachAnswers() {
		var coach = coach("Jordan Vale");
		var athlete = athlete("Riley Stone");

		var response = request(athlete, coach);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		var body = response.getBody();
		assertThat(body.get("status").asString()).isEqualTo("PENDING");
		assertThat(body.get("coachId").asString()).isEqualTo(coach.id().toString());
		assertThat(body.get("coachName").asString()).isEqualTo("Jordan Vale");
		assertThat(body.get("athleteId").asString()).isEqualTo(athlete.id().toString());
		assertThat(body.get("athleteName").asString()).isEqualTo("Riley Stone");
		assertThat(body.get("requestedAt").isNull()).isFalse();
		assertThat(body.get("startedAt").isNull()).isTrue();
		assertThat(roster.coaches(coach.id(), athlete.id())).isFalse();
		assertThat(current(athlete).getBody().get("id")).isEqualTo(body.get("id"));
	}

	@Test
	void aCoachWhoTakesNoSubscriptionsRefusesTheRequest() {
		var coach = coach("Jordan Vale");
		settings(coach, null, false, false);

		var response = request(athlete("Riley Stone"), coach);

		assertConflict(response);
	}

	@Test
	void aCoachAtTheMaximumRefusesTheRequest() {
		var coach = coach("Jordan Vale");
		settings(coach, 1, true, true);
		request(athlete("Riley Stone"), coach);

		var response = request(athlete("Casey Lark"), coach);

		assertConflict(response);
	}

	@Test
	void aSecondPendingRequestToTheSameCoachIsRefused() {
		var coach = coach("Jordan Vale");
		var athlete = athlete("Riley Stone");
		request(athlete, coach);

		var second = request(athlete, coach);

		assertConflict(second);
		assertThat(list(coach, "PENDING")).hasSize(1);
	}

	@Test
	void aRequestToTheCurrentCoachIsRefused() {
		var coach = coach("Jordan Vale");
		var athlete = athlete("Riley Stone");
		accept(coach, idOf(request(athlete, coach)));

		assertConflict(request(athlete, coach));
	}

	@Test
	void withAutoAcceptAndRoomTheRequestIsActiveAtOnce() {
		var coach = coach("Jordan Vale");
		settings(coach, 2, true, true);
		var athlete = athlete("Riley Stone");

		var response = request(athlete, coach);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		assertThat(response.getBody().get("status").asString()).isEqualTo("ACTIVE");
		assertThat(response.getBody().get("startedAt").isNull()).isFalse();
		assertThat(roster.coaches(coach.id(), athlete.id())).isTrue();
		assertThat(events.of(SubscriptionStarted.class))
			.anyMatch(event -> event.coachId().equals(coach.id()) && event.athleteId().equals(athlete.id()));
	}

	@Test
	void theCoachListsRequestsAndAthletesByStatus() {
		var coach = coach("Jordan Vale");
		var riley = athlete("Riley Stone");
		var casey = athlete("Casey Lark");
		var morgan = athlete("Morgan Ash");
		request(riley, coach);
		accept(coach, idOf(request(casey, coach)));
		decline(coach, idOf(request(morgan, coach)));

		assertThat(list(coach, "PENDING")).extracting(node -> node.get("athleteName").asString()).containsExactly("Riley Stone");
		assertThat(list(coach, "ACTIVE")).extracting(node -> node.get("athleteName").asString()).containsExactly("Casey Lark");
		assertThat(list(coach, "DECLINED")).extracting(node -> node.get("athleteName").asString()).containsExactly("Morgan Ash");
		assertThat(list(coach, null)).hasSize(3);
	}

	@Test
	void anUnknownStatusIsABadRequest() {
		var coach = coach("Jordan Vale");

		var response = coach.client().get().uri("/api/v1/coach/subscriptions?status=MAYBE").retrieve().toEntity(JsonNode.class);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
	}

	@Test
	void acceptingStartsTheSubscription() {
		var coach = coach("Jordan Vale");
		var athlete = athlete("Riley Stone");
		var id = idOf(request(athlete, coach));

		var response = accept(coach, id);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody().get("status").asString()).isEqualTo("ACTIVE");
		assertThat(current(athlete).getBody().get("status").asString()).isEqualTo("ACTIVE");
		assertThat(roster.coaches(coach.id(), athlete.id())).isTrue();
		assertThat(roster.athletesOf(coach.id())).extracting(AccountView::name).containsExactly("Riley Stone");
		assertThat(events.of(SubscriptionStarted.class)).anyMatch(event -> event.subscriptionId().toString().equals(id));
	}

	@Test
	void decliningLeavesTheAthleteWithoutACoach() {
		var coach = coach("Jordan Vale");
		var athlete = athlete("Riley Stone");
		var id = idOf(request(athlete, coach));

		var response = decline(coach, id);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody().get("status").asString()).isEqualTo("DECLINED");
		assertThat(roster.coaches(coach.id(), athlete.id())).isFalse();
		assertThat(current(athlete).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
	}

	@Test
	void onlyAPendingRequestCanBeAcceptedOrDeclined() {
		var coach = coach("Jordan Vale");
		var accepted = idOf(request(athlete("Riley Stone"), coach));
		accept(coach, accepted);
		var declined = idOf(request(athlete("Casey Lark"), coach));
		decline(coach, declined);

		assertConflict(accept(coach, accepted));
		assertConflict(decline(coach, accepted));
		assertConflict(accept(coach, declined));
	}

	@Test
	void acceptingAtTheMaximumIsRefused() {
		var coach = coach("Jordan Vale");
		var first = idOf(request(athlete("Riley Stone"), coach));
		var second = idOf(request(athlete("Casey Lark"), coach));
		settings(coach, 1, false, true);
		accept(coach, first);

		assertConflict(accept(coach, second));
		assertThat(roster.athletesOf(coach.id())).hasSize(1);
	}

	@Test
	void anAthleteHasOneCoachAtATime() {
		var jordan = coach("Jordan Vale");
		var sam = coach("Sam Reyes");
		var athlete = athlete("Riley Stone");
		var withJordan = idOf(request(athlete, jordan));
		accept(jordan, withJordan);
		var withSam = idOf(request(athlete, sam));

		accept(sam, withSam);

		assertThat(roster.coaches(jordan.id(), athlete.id())).isFalse();
		assertThat(roster.coaches(sam.id(), athlete.id())).isTrue();
		assertThat(list(jordan, "ENDED")).extracting(node -> node.get("id").asString()).containsExactly(withJordan);
		assertThat(current(athlete).getBody().get("id").asString()).isEqualTo(withSam);
		assertThat(events.of(SubscriptionEnded.class)).anyMatch(event -> event.subscriptionId().toString().equals(withJordan)
			&& event.coachId().equals(jordan.id()));
	}

	@Test
	void theAthleteEndsTheSubscription() {
		var coach = coach("Jordan Vale");
		var athlete = athlete("Riley Stone");
		var id = idOf(request(athlete, coach));
		accept(coach, id);

		var response = end(athlete.client(), id);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody().get("status").asString()).isEqualTo("ENDED");
		assertThat(response.getBody().get("endedAt").isNull()).isFalse();
		assertThat(current(athlete).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(events.of(SubscriptionEnded.class)).anyMatch(event -> event.subscriptionId().toString().equals(id));
	}

	@Test
	void theCoachEndsTheSubscriptionAndLosesAccessThroughTheRoster() {
		var coach = coach("Jordan Vale");
		var athlete = athlete("Riley Stone");
		var id = idOf(request(athlete, coach));
		accept(coach, id);
		assertThat(roster.coaches(coach.id(), athlete.id())).isTrue();

		var response = end(coach.client(), id);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(roster.coaches(coach.id(), athlete.id())).isFalse();
		assertThat(roster.athletesOf(coach.id())).isEmpty();
	}

	@Test
	void onlyAnActiveSubscriptionCanBeEnded() {
		var coach = coach("Jordan Vale");
		var athlete = athlete("Riley Stone");
		var id = idOf(request(athlete, coach));

		assertConflict(end(athlete.client(), id));
		accept(coach, id);
		end(athlete.client(), id);
		assertConflict(end(coach.client(), id));
	}

	@Test
	void anAthleteWithoutASubscriptionHasNoCurrentOne() {
		assertThat(current(athlete("Riley Stone")).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
	}

	@Test
	void acceptingConcurrentlyAtTheMaximumLetsExactlyOneSucceed() throws Exception {
		var coach = coach("Jordan Vale");
		var ids = new ArrayList<String>();
		for (var i = 0; i < 6; i++) {
			ids.add(idOf(request(athlete("Athlete " + i), coach)));
		}
		settings(coach, 1, false, true);

		var start = new CountDownLatch(1);
		var statuses = new ArrayList<HttpStatusCode>();
		try (var pool = Executors.newFixedThreadPool(ids.size())) {
			var answers = new ArrayList<Future<HttpStatusCode>>();
			for (var id : ids) {
				answers.add(pool.submit(() -> {
					start.await();
					return accept(coach, id).getStatusCode();
				}));
			}
			start.countDown();
			for (var answer : answers) {
				statuses.add(answer.get());
			}
		}

		assertThat(statuses).filteredOn(status -> status.equals(HttpStatus.OK)).hasSize(1);
		assertThat(statuses).filteredOn(status -> status.equals(HttpStatus.CONFLICT)).hasSize(ids.size() - 1);
		assertThat(roster.athletesOf(coach.id())).hasSize(1);
	}

	@Test
	void theDirectoryShowsACoachAtTheMaximumAsNotTakingSubscriptions() {
		var coach = coach("Jordan Vale");
		settings(coach, 1, true, true);
		assertThat(profile(coach).get("takesSubscriptions").asBoolean()).isTrue();

		request(athlete("Riley Stone"), coach);

		assertThat(profile(coach).get("takesSubscriptions").asBoolean()).isFalse();
	}

	// R1: another coach's subscription answers 404, never 403.

	@Test
	void anotherCoachCannotSeeAcceptDeclineOrEndTheSubscription() {
		var jordan = coach("Jordan Vale");
		var sam = coach("Sam Reyes");
		var athlete = athlete("Riley Stone");
		var pending = idOf(request(athlete, jordan));
		var active = idOf(request(athlete("Casey Lark"), jordan));
		accept(jordan, active);

		assertThat(accept(sam, pending).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(decline(sam, pending).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(end(sam.client(), active).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(list(sam, null)).isEmpty();
		assertThat(roster.coaches(sam.id(), athlete.id())).isFalse();
	}

	@Test
	void anotherAthleteCannotEndTheSubscription() {
		var coach = coach("Jordan Vale");
		var id = idOf(request(athlete("Riley Stone"), coach));
		accept(coach, id);

		var response = end(athlete("Casey Lark").client(), id);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
	}

	@Test
	void anUnknownSubscriptionOrCoachAnswersNotFound() {
		var coach = coach("Jordan Vale");
		var athlete = athlete("Riley Stone");
		var unknown = UUID.randomUUID().toString();

		assertThat(accept(coach, unknown).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(end(athlete.client(), unknown).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(athlete.client().post().uri("/api/v1/coaches/{id}/subscriptions", UUID.randomUUID())
			.retrieve().toEntity(JsonNode.class).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		// An athlete is not a coach, so they cannot be subscribed to either.
		assertThat(athlete.client().post().uri("/api/v1/coaches/{id}/subscriptions", athlete("Casey Lark").id())
			.retrieve().toEntity(JsonNode.class).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
	}

	@Test
	void eachSideUsesOnlyItsOwnRoutes() {
		var coach = coach("Jordan Vale");
		var athlete = athlete("Riley Stone");
		var id = idOf(request(athlete, coach));

		assertThat(coach.client().post().uri("/api/v1/coaches/{id}/subscriptions", coach.id())
			.retrieve().toBodilessEntity().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
		assertThat(athlete.client().get().uri("/api/v1/coach/subscriptions")
			.retrieve().toBodilessEntity().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
		assertThat(athlete.client().post().uri("/api/v1/coach/subscriptions/{id}/accept", id)
			.retrieve().toBodilessEntity().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
		assertThat(coach.client().get().uri("/api/v1/athlete/subscription")
			.retrieve().toBodilessEntity().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
		assertThat(api.anonymous().post().uri("/api/v1/subscriptions/{id}/end", id)
			.retrieve().toBodilessEntity().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
	}

	private CoachFixture coach(String name) {
		return CoachFixture.signUp(api, jwts, name);
	}

	private AthleteFixture athlete(String name) {
		return AthleteFixture.signUp(api, jwts, name);
	}

	private void settings(CoachFixture coach, Integer maxAthletes, boolean autoAccept, boolean acceptsSubscriptions) {
		var body = new HashMap<String, Object>();
		body.put("maxAthletes", maxAthletes);
		body.put("autoAccept", autoAccept);
		body.put("acceptsSubscriptions", acceptsSubscriptions);
		body.put("acceptsExternalReviews", false);
		var response = coach.client().put().uri("/api/v1/coach/settings").body(body).retrieve().toBodilessEntity();
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
	}

	private static ResponseEntity<JsonNode> request(AthleteFixture athlete, CoachFixture coach) {
		return athlete.client().post().uri("/api/v1/coaches/{id}/subscriptions", coach.id())
			.retrieve().toEntity(JsonNode.class);
	}

	private static ResponseEntity<JsonNode> accept(CoachFixture coach, String id) {
		return coach.client().post().uri("/api/v1/coach/subscriptions/{id}/accept", id).retrieve().toEntity(JsonNode.class);
	}

	private static ResponseEntity<JsonNode> decline(CoachFixture coach, String id) {
		return coach.client().post().uri("/api/v1/coach/subscriptions/{id}/decline", id).retrieve().toEntity(JsonNode.class);
	}

	private static ResponseEntity<JsonNode> end(RestClient client, String id) {
		return client.post().uri("/api/v1/subscriptions/{id}/end", id).retrieve().toEntity(JsonNode.class);
	}

	private static ResponseEntity<JsonNode> current(AthleteFixture athlete) {
		return athlete.client().get().uri("/api/v1/athlete/subscription").retrieve().toEntity(JsonNode.class);
	}

	private static List<JsonNode> list(CoachFixture coach, String status) {
		var uri = status == null ? "/api/v1/coach/subscriptions" : "/api/v1/coach/subscriptions?status=" + status;
		var response = coach.client().get().uri(uri).retrieve().toEntity(JsonNode.class);
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		var items = new ArrayList<JsonNode>();
		response.getBody().forEach(items::add);
		return items;
	}

	private static JsonNode profile(CoachFixture coach) {
		return coach.client().get().uri("/api/v1/coaches/{id}", coach.id()).retrieve().body(JsonNode.class);
	}

	private static String idOf(ResponseEntity<JsonNode> response) {
		assertThat(response.getStatusCode().is2xxSuccessful()).as("status %s", response.getStatusCode()).isTrue();
		return response.getBody().get("id").asString();
	}

	private static void assertConflict(ResponseEntity<JsonNode> response) {
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
		assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
	}

}

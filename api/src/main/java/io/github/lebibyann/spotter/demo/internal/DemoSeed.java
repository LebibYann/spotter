package io.github.lebibyann.spotter.demo.internal;

import io.github.lebibyann.spotter.identity.DemoCast;
import io.github.lebibyann.spotter.shared.security.Role;
import io.github.lebibyann.spotter.shared.security.TokenIssuer;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

/**
 * Seeds the demo through the API itself, as the coach and the athletes would, so the data passes every
 * rule and stays valid as the modules change (D41). It tells the milestone 2 story: a coach with a
 * profile, one athlete accepted by hand and two by auto-accept, a four-week program assigned to all
 * three, past sessions logged with maxes, one session edited by hand, then version 2, which moves the
 * upcoming sessions and leaves the edited one as edited (R2, D31). Every name and number is invented.
 * Any error answer stops the seed, so a broken demo shows in the log instead of serving half its data.
 */
@Component
@ConditionalOnBooleanProperty("spotter.demo.enabled")
class DemoSeed {

	private static final String BIO = "Strength coach for lifters getting ready for their first meet. "
			+ "Three sessions a week, a lighter week every fourth.";
	private static final String PROGRAM = "Four-week strength block";

	private static final String SQUAT = "Back Squat";
	private static final String BENCH = "Bench Press";
	private static final String DEADLIFT = "Deadlift";
	private static final String PRESS = "Overhead Press";
	private static final String ROW = "Barbell Row";
	private static final String PULL_UP = "Pull-Up";

	/** % of max for each week; week 4 is the deload. Version 2 adds 2.5 % to the first three weeks. */
	private static final List<Double> VERSION_1 = List.of(70.0, 75.0, 80.0, 60.0);
	private static final List<Double> VERSION_2 = List.of(72.5, 77.5, 82.5, 60.0);

	/** Each athlete's tested maxes, in kg. */
	private static final List<Map<String, Double>> MAXES = List.of(
		Map.of(SQUAT, 140.0, BENCH, 100.0, DEADLIFT, 170.0, PRESS, 62.5),
		Map.of(SQUAT, 115.0, BENCH, 72.5, DEADLIFT, 140.0, PRESS, 47.5),
		Map.of(SQUAT, 160.0, BENCH, 110.0, DEADLIFT, 195.0, PRESS, 70.0));

	/** How many past sessions each athlete logged, so adherence differs between them. */
	private static final List<Integer> LOGGED = List.of(4, 3, 2);

	/** The assignment started this many days ago: four sessions are past, the fifth is today. */
	private static final int STARTED_DAYS_AGO = 9;

	/** The load lifted where the plan gives an RPE rather than a load. */
	private static final Map<String, Double> RPE_LOADS = Map.of(ROW, 60.0, PULL_UP, 0.0);

	private final WebServerApplicationContext server;
	private final TokenIssuer tokens;
	private final Clock clock;

	DemoSeed(WebServerApplicationContext server, TokenIssuer tokens, Clock clock) {
		this.server = server;
		this.tokens = tokens;
		this.clock = clock;
	}

	void seed(DemoCast cast) {
		var coach = client(cast.coachId(), Role.COACH);
		var athletes = cast.athleteIds().stream().map(id -> client(id, Role.ATHLETE)).toList();
		var today = LocalDate.now(clock);

		put(coach, "/api/v1/coach/profile", new Profile(BIO, List.of("Powerlifting", "Strength training")));
		put(coach, "/api/v1/coach/settings", new Settings(null, false, true, false));
		var request = post(athletes.getFirst(), "/api/v1/coaches/" + cast.coachId() + "/subscriptions", null);
		post(coach, "/api/v1/coach/subscriptions/" + request.get("id").asString() + "/accept", null);
		put(coach, "/api/v1/coach/settings", new Settings(null, true, true, false));
		athletes.stream().skip(1)
			.forEach(athlete -> post(athlete, "/api/v1/coaches/" + cast.coachId() + "/subscriptions", null));

		var exercises = exerciseIds(coach);
		for (var i = 0; i < athletes.size(); i++) {
			for (var max : MAXES.get(i).entrySet()) {
				post(athletes.get(i), "/api/v1/athlete/maxes", new TestedMax(exercises.get(max.getKey()),
						BigDecimal.valueOf(max.getValue()), today.minusDays(STARTED_DAYS_AGO + 5)));
			}
		}

		var program = "/api/v1/programs/" + post(coach, "/api/v1/programs", new NewProgram(PROGRAM)).get("id").asString();
		replaceDraft(coach, program, weeks(exercises, VERSION_1));
		post(coach, program + "/versions", null);
		var start = today.minusDays(STARTED_DAYS_AGO);
		post(coach, program + "/assignments", new Assign(cast.athleteIds(), start));

		var rpeLoads = new HashMap<UUID, Double>();
		RPE_LOADS.forEach((name, kg) -> rpeLoads.put(exercises.get(name), kg));
		for (var i = 0; i < athletes.size(); i++) {
			logPastSessions(athletes.get(i), start, today, LOGGED.get(i), rpeLoads);
		}

		editNextSession(coach, cast.athleteIds().getFirst(), today);
		replaceDraft(coach, program, weeks(exercises, VERSION_2));
		post(coach, program + "/versions", null);
	}

	private Map<String, UUID> exerciseIds(RestClient coach) {
		var ids = new HashMap<String, UUID>();
		for (var exercise : get(coach, "/api/v1/exercises")) {
			ids.put(exercise.get("name").asString(), UUID.fromString(exercise.get("id").asString()));
		}
		return ids;
	}

	private static List<Week> weeks(Map<String, UUID> exercises, List<Double> percents) {
		var weeks = new ArrayList<Week>();
		for (var percent : percents) {
			var heavy = BigDecimal.valueOf(percent);
			var volume = BigDecimal.valueOf(percent - 10);
			weeks.add(new Week(List.of(
				new Session(List.of(
					percentOfMax(exercises.get(SQUAT), 4, 5, heavy),
					percentOfMax(exercises.get(BENCH), 4, 5, heavy),
					rpe(exercises.get(ROW), 3, 8, 8))),
				new Session(List.of(
					percentOfMax(exercises.get(DEADLIFT), 3, 5, heavy),
					percentOfMax(exercises.get(PRESS), 4, 6, heavy),
					rpe(exercises.get(PULL_UP), 3, 8, 8))),
				new Session(List.of(
					percentOfMax(exercises.get(SQUAT), 3, 8, volume),
					percentOfMax(exercises.get(BENCH), 3, 8, volume),
					rpe(exercises.get(ROW), 3, 10, 7))))));
		}
		return weeks;
	}

	private static Exercise percentOfMax(UUID exerciseId, int sets, int reps, BigDecimal percent) {
		return new Exercise(exerciseId, sets, reps, 180, "PERCENT_OF_MAX", percent);
	}

	private static Exercise rpe(UUID exerciseId, int sets, int reps, int rpe) {
		return new Exercise(exerciseId, sets, reps, 120, "RPE", BigDecimal.valueOf(rpe));
	}

	private void replaceDraft(RestClient coach, String program, List<Week> weeks) {
		var revision = get(coach, program).get("draft").get("revision").asLong();
		put(coach, program + "/draft", new Draft(revision, weeks));
	}

	/** Logs the athlete's first past sessions as planned: each set at its target load, RPE 8. */
	private void logPastSessions(RestClient athlete, LocalDate start, LocalDate today, int count,
			Map<UUID, Double> rpeLoads) {
		var sessions = get(athlete, "/api/v1/athlete/sessions?from=" + start + "&to=" + today.minusDays(1))
			.get("sessions");
		for (var i = 0; i < count && i < sessions.size(); i++) {
			var session = sessions.get(i);
			var sets = new ArrayList<LoggedSet>();
			for (var exercise : session.get("exercises")) {
				var exerciseId = UUID.fromString(exercise.get("exerciseId").asString());
				var target = exercise.get("target");
				var kg = "KG".equals(target.get("kind").asString())
					? target.get("value").decimalValue()
					: BigDecimal.valueOf(rpeLoads.getOrDefault(exerciseId, 0.0));
				for (var s = 0; s < exercise.get("sets").asInt(); s++) {
					sets.add(new LoggedSet(exerciseId, kg, exercise.get("reps").asInt(), BigDecimal.valueOf(8)));
				}
			}
			post(athlete, "/api/v1/athlete/sessions/" + session.get("id").asString() + "/log", new Sets(sets));
		}
	}

	/** The coach drops a set from the first exercise of the athlete's next session (D31). */
	private void editNextSession(RestClient coach, UUID athleteId, LocalDate today) {
		var plan = "/api/v1/athletes/" + athleteId + "/plan";
		for (var session : get(coach, plan).get("sessions")) {
			if (session.get("logged").asBoolean() || LocalDate.parse(session.get("on").asString()).isBefore(today)) {
				continue;
			}
			var exercises = new ArrayList<Exercise>();
			for (var exercise : session.get("exercises")) {
				var sets = exercise.get("sets").asInt();
				exercises.add(new Exercise(UUID.fromString(exercise.get("exerciseId").asString()),
						exercises.isEmpty() ? Math.max(1, sets - 1) : sets, exercise.get("reps").asInt(),
						exercise.get("restSeconds").asInt(), exercise.get("loadType").asString(),
						exercise.get("loadValue").decimalValue()));
			}
			put(coach, plan + "/sessions/" + session.get("id").asString(), new Session(exercises));
			return;
		}
		throw new IllegalStateException("The demo athlete has no upcoming session to edit.");
	}

	private RestClient client(UUID accountId, Role role) {
		return RestClient.builder()
			.baseUrl("http://localhost:" + server.getWebServer().getPort())
			.defaultHeader("Authorization", "Bearer " + tokens.issue(accountId, role))
			.build();
	}

	private static JsonNode get(RestClient client, String uri) {
		return client.get().uri(uri).retrieve().body(JsonNode.class);
	}

	private static JsonNode post(RestClient client, String uri, Object body) {
		var request = client.post().uri(uri);
		if (body != null) {
			request.body(body);
		}
		return request.retrieve().body(JsonNode.class);
	}

	private static void put(RestClient client, String uri, Object body) {
		client.put().uri(uri).body(body).retrieve().toBodilessEntity();
	}

	private record Profile(String bio, List<String> sports) {
	}

	private record Settings(Integer maxAthletes, boolean autoAccept, boolean acceptsSubscriptions,
			boolean acceptsExternalReviews) {
	}

	private record TestedMax(UUID exerciseId, BigDecimal kg, LocalDate testedOn) {
	}

	private record NewProgram(String name) {
	}

	private record Draft(long revision, List<Week> weeks) {
	}

	private record Week(List<Session> sessions) {
	}

	private record Session(List<Exercise> exercises) {
	}

	private record Exercise(UUID exerciseId, int sets, int reps, int restSeconds, String loadType,
			BigDecimal loadValue) {
	}

	private record Assign(List<UUID> athleteIds, LocalDate startOn) {
	}

	private record LoggedSet(UUID exerciseId, BigDecimal kg, int reps, BigDecimal rpe) {
	}

	private record Sets(List<LoggedSet> sets) {
	}

}

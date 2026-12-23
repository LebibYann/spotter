package io.github.lebibyann.spotter.identity.internal;

import io.github.lebibyann.spotter.identity.CoachSettingsView;
import io.github.lebibyann.spotter.identity.Coaches;
import io.github.lebibyann.spotter.shared.security.CurrentUser;
import io.github.lebibyann.spotter.shared.security.Role;
import io.github.lebibyann.spotter.shared.web.ResourceNotFound;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.ErrorResponseException;

/**
 * Coach profiles and settings, and the directory that searches them (D29). A coach who never saved
 * either has no row, so every read joins from the account and falls back to the defaults. The
 * directory reads straight from SQL because it filters on the elements of the sports array.
 */
@Service
@Transactional(readOnly = true)
class CoachDirectory implements Coaches {

	private static final String SELECT = """
		select a.id, a.name, coalesce(p.bio, '') as bio, coalesce(p.sports, array[]::text[]) as sports,
			s.max_athletes, coalesce(s.accepts_subscriptions, true) as accepts_subscriptions,
			(select count(*) from subscription x where x.coach_id = a.id and x.status = 'ACTIVE') as active_athletes
		""";

	private static final String COACH_PROFILES = """
		from account a
		left join coach_profile p on p.coach_id = a.id
		left join coach_settings s on s.coach_id = a.id
		where a.role = 'COACH'
		""";

	/** A viewer without an account row is a real user: only a flagged account is in the demo world. */
	private static final String SAME_WORLD = """
		and a.demo = coalesce((select v.demo from account v where v.id = :viewer), false)
		""";

	private final JdbcClient jdbc;

	CoachDirectory(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	CoachProfile profileOf(CurrentUser caller) {
		requireCoach(caller);
		return find(caller.id()).orElseThrow(ResourceNotFound::new);
	}

	@Transactional
	CoachProfile saveProfile(CurrentUser caller, String bio, List<String> sports) {
		requireCoachAccount(caller);
		jdbc.sql("""
			insert into coach_profile (coach_id, bio, sports) values (:id, :bio, :sports)
			on conflict (coach_id) do update set bio = excluded.bio, sports = excluded.sports
			""")
			.param("id", caller.id()).param("bio", bio).param("sports", distinct(sports).toArray(String[]::new))
			.update();
		return profileOf(caller);
	}

	CoachSettingsView settingsOf(CurrentUser caller) {
		requireCoach(caller);
		return settingsOf(caller.id());
	}

	@Override
	public CoachSettingsView settingsOf(UUID coachId) {
		return jdbc.sql("""
			select max_athletes, auto_accept, accepts_subscriptions, accepts_external_reviews
			from coach_settings where coach_id = :id
			""")
			.param("id", coachId)
			.query((rs, row) -> new CoachSettingsView(
				(Integer) rs.getObject("max_athletes"), rs.getBoolean("auto_accept"),
				rs.getBoolean("accepts_subscriptions"), rs.getBoolean("accepts_external_reviews")))
			.optional().orElseGet(CoachSettingsView::defaults);
	}

	@Transactional
	CoachSettingsView saveSettings(CurrentUser caller, CoachSettingsView settings) {
		requireCoachAccount(caller);
		jdbc.sql("""
			insert into coach_settings (coach_id, max_athletes, auto_accept, accepts_subscriptions, accepts_external_reviews)
			values (:id, :max, :autoAccept, :subscriptions, :reviews)
			on conflict (coach_id) do update set max_athletes = excluded.max_athletes,
				auto_accept = excluded.auto_accept, accepts_subscriptions = excluded.accepts_subscriptions,
				accepts_external_reviews = excluded.accepts_external_reviews
			""")
			.param("id", caller.id()).param("max", settings.maxAthletes(), Types.INTEGER)
			.param("autoAccept", settings.autoAccept()).param("subscriptions", settings.acceptsSubscriptions())
			.param("reviews", settings.acceptsExternalReviews())
			.update();
		return settingsOf(caller.id());
	}

	/**
	 * Any signed-in user reads the directory; an id that names no coach, or a coach from the other world
	 * (demo or real, D41), answers 404 like a missing one (R1).
	 */
	CoachProfile profile(CurrentUser viewer, UUID coachId) {
		return jdbc.sql(SELECT + COACH_PROFILES + SAME_WORLD + "and a.id = :id")
			.param("id", coachId).param("viewer", viewer.id())
			.query(CoachDirectory::profile).optional().orElseThrow(ResourceNotFound::new);
	}

	/**
	 * Lists the coaches of the viewer's own world only (D41): a demo viewer sees demo coaches, anyone else real
	 * ones, because a demo account and a real one never subscribe to each other.
	 *
	 * @param query matches part of a name or of a sport, without letter case; blank matches all
	 * @param sport matches one whole sport, without letter case; blank matches all
	 */
	Paged<CoachProfile> search(CurrentUser viewer, String query, String sport, int page, int size) {
		var conditions = new StringBuilder(SAME_WORLD);
		var values = new HashMap<String, Object>();
		values.put("viewer", viewer.id());
		if (!query.isBlank()) {
			conditions.append("""
				and (lower(a.name) like lower(:pattern) escape '!'
					or exists (select 1 from unnest(p.sports) as sport where lower(sport) like lower(:pattern) escape '!'))
				""");
			values.put("pattern", "%" + escapeLike(query.strip()) + "%");
		}
		if (!sport.isBlank()) {
			conditions.append("and exists (select 1 from unnest(p.sports) as sport where lower(sport) = lower(:sport))\n");
			values.put("sport", sport.strip());
		}
		var total = jdbc.sql("select count(*) " + COACH_PROFILES + conditions)
			.params(values).query(Long.class).single();
		var items = jdbc.sql(SELECT + COACH_PROFILES + conditions + "order by lower(a.name), a.id limit :size offset :offset")
			.params(values).param("size", size).param("offset", (long) page * size)
			.query(CoachDirectory::profile).list();
		return new Paged<>(items, page, size, total);
	}

	private Optional<CoachProfile> find(UUID coachId) {
		return jdbc.sql(SELECT + COACH_PROFILES + "and a.id = :id").param("id", coachId)
			.query(CoachDirectory::profile).optional();
	}

	private static CoachProfile profile(ResultSet rs, int row) throws SQLException {
		var settings = new CoachSettingsView((Integer) rs.getObject("max_athletes"), false,
			rs.getBoolean("accepts_subscriptions"), false);
		return new CoachProfile(rs.getObject("id", UUID.class), rs.getString("name"), rs.getString("bio"),
			List.of((String[]) rs.getArray("sports").getArray()), settings.takesSubscriptions(rs.getInt("active_athletes")));
	}

	/** Strips each sport and drops a repeat that differs only by letter case, keeping the first. */
	private static List<String> distinct(List<String> sports) {
		var byLowerCase = new LinkedHashMap<String, String>();
		for (var sport : sports) {
			byLowerCase.putIfAbsent(sport.strip().toLowerCase(Locale.ROOT), sport.strip());
		}
		return new ArrayList<>(byLowerCase.values());
	}

	private void requireCoachAccount(CurrentUser caller) {
		requireCoach(caller);
		var exists = jdbc.sql("select exists (select 1 from account where id = :id and role = 'COACH')")
			.param("id", caller.id()).query(Boolean.class).single();
		if (!exists) {
			throw new ResourceNotFound();
		}
	}

	/** Only a coach has a profile or settings. The role says nothing about any one coach, so 403 reveals nothing (R1). */
	private static void requireCoach(CurrentUser caller) {
		if (caller.role() != Role.COACH) {
			throw new ErrorResponseException(HttpStatus.FORBIDDEN);
		}
	}

	private static String escapeLike(String text) {
		return text.replace("!", "!!").replace("%", "!%").replace("_", "!_");
	}

	/** A coach's public entry (D29). The settings stay private: only {@code takesSubscriptions} shows. */
	record CoachProfile(UUID id, String name, String bio, List<String> sports, boolean takesSubscriptions) {
	}

	record Paged<T>(List<T> items, int page, int size, long total) {
	}

}

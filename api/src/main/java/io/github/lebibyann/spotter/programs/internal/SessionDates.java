package io.github.lebibyann.spotter.programs.internal;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Places a version's sessions on dates from an assignment's start. A version names no weekdays, so
 * week n starts 7 (n - 1) days after the start and its sessions spread evenly over the week: three
 * sessions fall on days 0, 2 and 4, two on days 0 and 3.
 */
final class SessionDates {

	private static final int DAYS_PER_WEEK = 7;

	private SessionDates() {
	}

	static List<DatedSession> of(Plan plan, LocalDate startOn) {
		var dated = new ArrayList<DatedSession>();
		for (var w = 0; w < plan.weeks().size(); w++) {
			var sessions = plan.weeks().get(w).sessions();
			for (var s = 0; s < sessions.size(); s++) {
				var day = w * DAYS_PER_WEEK + s * DAYS_PER_WEEK / sessions.size();
				dated.add(new DatedSession(w + 1, s + 1, startOn.plusDays(day), sessions.get(s)));
			}
		}
		return dated;
	}

}

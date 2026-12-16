package io.github.lebibyann.spotter.programs.internal;

import io.github.lebibyann.spotter.identity.DemoAccountsReset;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Deletes the demo accounts' programs, versions and plans when the demo is reset (D41). The only code
 * that deletes a version: a version stays read-only (boundary 5), but a demo coach's versions go with
 * the rest of the demo. Rows are chosen by the demo athlete or the demo coach alone. If a real athlete
 * followed a demo program, the foreign keys stop the reset instead of deleting their plan.
 */
@Component
class ProgramDemoErasure {

	/** After {@code JournalDemoErasure}, which deletes the logs that point to these rows. */
	static final int ORDER = 2;

	private final JdbcClient jdbc;

	ProgramDemoErasure(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@EventListener
	@Order(ORDER)
	void on(DemoAccountsReset reset) {
		var ids = reset.accountIds();
		jdbc.sql("delete from athlete_plan_session where athlete_id in (:ids)").param("ids", ids).update();
		jdbc.sql("delete from assignment where athlete_id in (:ids)").param("ids", ids).update();
		jdbc.sql("""
			delete from program_version where program_id in (select id from program where coach_id in (:ids))
			""").param("ids", ids).update();
		jdbc.sql("delete from program where coach_id in (:ids)").param("ids", ids).update();
	}

}

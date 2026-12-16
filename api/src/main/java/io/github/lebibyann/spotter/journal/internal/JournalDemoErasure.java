package io.github.lebibyann.spotter.journal.internal;

import io.github.lebibyann.spotter.identity.DemoAccountsReset;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Deletes the demo athletes' logs and maxes when the demo is reset (D41), after {@code TrackingDemoErasure}. */
@Component
class JournalDemoErasure {

	/** Before {@code ProgramDemoErasure}: a logged session points to a planned session and a program. */
	static final int ORDER = 1;

	private final JdbcClient jdbc;

	JournalDemoErasure(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@EventListener
	@Order(ORDER)
	void on(DemoAccountsReset reset) {
		var ids = reset.accountIds();
		jdbc.sql("delete from logged_session where athlete_id in (:ids)").param("ids", ids).update();
		jdbc.sql("delete from athlete_max where athlete_id in (:ids)").param("ids", ids).update();
	}

}

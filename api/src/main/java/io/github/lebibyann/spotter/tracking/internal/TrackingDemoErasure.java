package io.github.lebibyann.spotter.tracking.internal;

import io.github.lebibyann.spotter.identity.DemoAccountsReset;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Deletes what tracking keeps for the demo athletes when the demo is reset (D41). */
@Component
class TrackingDemoErasure {

	/** Before {@code JournalDemoErasure}: a tracked session points to a logged session. */
	static final int ORDER = 0;

	private final JdbcClient jdbc;

	TrackingDemoErasure(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@EventListener
	@Order(ORDER)
	void on(DemoAccountsReset reset) {
		jdbc.sql("delete from tracked_session where athlete_id in (:ids)").param("ids", reset.accountIds()).update();
	}

}

package io.github.lebibyann.spotter.exercises.internal;

import io.github.lebibyann.spotter.identity.DemoAccountsReset;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Deletes the exercises a visitor created as the demo coach when the demo is reset (D41). */
@Component
class ExerciseDemoErasure {

	private final JdbcClient jdbc;

	ExerciseDemoErasure(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@EventListener
	void on(DemoAccountsReset reset) {
		jdbc.sql("delete from exercise where coach_id in (:ids)").param("ids", reset.accountIds()).update();
	}

}

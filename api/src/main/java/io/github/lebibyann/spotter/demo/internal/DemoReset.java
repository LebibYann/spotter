package io.github.lebibyann.spotter.demo.internal;

import io.github.lebibyann.spotter.identity.DemoAccounts;
import java.sql.Connection;
import java.sql.SQLException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Resets the demo on start, so a fresh deployment has its data, and then every
 * {@code spotter.demo.reset-every} (an hour by default), so one visitor's changes do not stay for the
 * next (D39, D41). A reset deletes everything the demo accounts own and seeds it again, so it ends in
 * the same state whatever a visitor did or whether an earlier reset stopped halfway.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnBooleanProperty("spotter.demo.enabled")
@EnableScheduling
class DemoReset {

	private static final Logger log = LoggerFactory.getLogger(DemoReset.class);

	/** Any fixed number: it names the lock that keeps two instances from resetting at once. */
	private static final long LOCK = 0x5370_6f74_6465_6d6fL;

	private final DemoAccounts accounts;
	private final DemoSeed seed;
	private final JdbcTemplate jdbc;

	DemoReset(DemoAccounts accounts, DemoSeed seed, JdbcTemplate jdbc) {
		this.accounts = accounts;
		this.seed = seed;
		this.jdbc = jdbc;
	}

	/** A failure here stops the start: a demo with no data, or one that met a real account, must not run. */
	@EventListener(ApplicationReadyEvent.class)
	void onStart() {
		reset();
	}

	@Scheduled(fixedDelayString = "${spotter.demo.reset-every:PT1H}",
			initialDelayString = "${spotter.demo.reset-every:PT1H}")
	void onSchedule() {
		reset();
	}

	/**
	 * Holds a PostgreSQL advisory lock on one connection while the reset runs on others, so a second
	 * instance skips its reset instead of seeding a second copy. The lock ends with the session if the
	 * instance dies.
	 */
	void reset() {
		jdbc.execute((ConnectionCallback<Void>) connection -> {
			if (!lock(connection, "select pg_try_advisory_lock(?)")) {
				log.info("Another instance is resetting the demo; this one skips.");
				return null;
			}
			try {
				seed.seed(accounts.reset());
				log.info("Demo reset.");
			}
			finally {
				lock(connection, "select pg_advisory_unlock(?)");
			}
			return null;
		});
	}

	private static boolean lock(Connection connection, String sql) throws SQLException {
		try (var statement = connection.prepareStatement(sql)) {
			statement.setLong(1, LOCK);
			try (var result = statement.executeQuery()) {
				return result.next() && result.getBoolean(1);
			}
		}
	}

}

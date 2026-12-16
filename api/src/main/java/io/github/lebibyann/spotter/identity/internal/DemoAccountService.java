package io.github.lebibyann.spotter.identity.internal;

import io.github.lebibyann.spotter.identity.DemoAccounts;
import io.github.lebibyann.spotter.identity.DemoAccountsReset;
import io.github.lebibyann.spotter.identity.DemoCast;
import io.github.lebibyann.spotter.shared.security.Role;
import io.github.lebibyann.spotter.shared.security.TokenIssuer;
import io.github.lebibyann.spotter.shared.web.ResourceNotFound;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The demo accounts (D39, D41). Exists only where the demo is enabled. The demo sign-in reaches only
 * accounts flagged as demo, found by these fixed emails, so it cannot sign in a real account. The
 * {@code .invalid} domain is reserved (RFC 2606): no mailbox can hold these addresses.
 */
@Service
@ConditionalOnBooleanProperty("spotter.demo.enabled")
class DemoAccountService implements DemoAccounts {

	private static final Cast COACH = new Cast("coach@demo.spotter.invalid", "Sam Rivera", Role.COACH);
	private static final List<Cast> ATHLETES = List.of(
		new Cast("athlete1@demo.spotter.invalid", "Jordan Blake", Role.ATHLETE),
		new Cast("athlete2@demo.spotter.invalid", "Casey Morgan", Role.ATHLETE),
		new Cast("athlete3@demo.spotter.invalid", "Riley Chen", Role.ATHLETE));

	private final AccountRepository accounts;
	private final PasswordEncoder passwords;
	private final TokenIssuer tokens;
	private final JdbcClient jdbc;
	private final ApplicationEventPublisher events;
	private final SecureRandom random = new SecureRandom();

	DemoAccountService(AccountRepository accounts, PasswordEncoder passwords, TokenIssuer tokens, JdbcClient jdbc,
			ApplicationEventPublisher events) {
		this.accounts = accounts;
		this.passwords = passwords;
		this.tokens = tokens;
		this.jdbc = jdbc;
		this.events = events;
	}

	@Override
	@Transactional
	public DemoCast reset() {
		var coach = ensure(COACH);
		var athletes = ATHLETES.stream().map(this::ensure).toList();
		var ids = new HashSet<>(athletes);
		ids.add(coach);
		events.publishEvent(new DemoAccountsReset(ids));
		jdbc.sql("delete from subscription where athlete_id in (:ids) or coach_id in (:ids)").param("ids", ids).update();
		jdbc.sql("delete from coach_profile where coach_id in (:ids)").param("ids", ids).update();
		jdbc.sql("delete from coach_settings where coach_id in (:ids)").param("ids", ids).update();
		return new DemoCast(coach, athletes);
	}

	/** @return a token for the demo coach or the first demo athlete, or 404 before the first reset */
	@Transactional(readOnly = true)
	String signIn(Role role) {
		var cast = switch (role) {
			case COACH -> COACH;
			case ATHLETE -> ATHLETES.getFirst();
			case ADMIN -> throw new ResourceNotFound();
		};
		var account = accounts.findByEmail(cast.email()).filter(Account::isDemo).orElseThrow(ResourceNotFound::new);
		return tokens.issue(account.id(), account.role());
	}

	private UUID ensure(Cast cast) {
		var existing = accounts.findByEmail(cast.email());
		if (existing.isPresent()) {
			var account = existing.get();
			if (!account.isDemo() || account.role() != cast.role()) {
				throw new IllegalStateException(cast.email() + " belongs to an account that is not the demo "
						+ cast.role().name().toLowerCase() + ", so the demo will not take it over.");
			}
			return account.id();
		}
		return accounts.saveAndFlush(Account.demo(cast.email(), passwords.encode(unknowablePassword()), cast.name(),
				cast.role())).id();
	}

	/** Hashed, then forgotten: nobody, not even the server, knows a demo account's password. */
	private String unknowablePassword() {
		var bytes = new byte[32];
		random.nextBytes(bytes);
		return Base64.getEncoder().encodeToString(bytes);
	}

	private record Cast(String email, String name, Role role) {
	}

}

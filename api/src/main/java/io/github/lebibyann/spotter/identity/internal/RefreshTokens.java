package io.github.lebibyann.spotter.identity.internal;

import io.github.lebibyann.spotter.shared.security.TokenIssuer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Rotating refresh tokens (D43). A sign-in starts a family; each refresh trades the token for a
 * successor in the same family; a token reused after the grace window revokes the family.
 */
@Service
@EnableConfigurationProperties(RefreshTokenProperties.class)
class RefreshTokens {

	private final JdbcClient jdbc;
	private final AccountRepository accounts;
	private final TokenIssuer access;
	private final RefreshTokenProperties properties;
	private final Clock clock;
	private final SecureRandom random = new SecureRandom();

	RefreshTokens(JdbcClient jdbc, AccountRepository accounts, TokenIssuer access, RefreshTokenProperties properties,
			Clock clock) {
		this.jdbc = jdbc;
		this.accounts = accounts;
		this.access = access;
		this.properties = properties;
		this.clock = clock;
	}

	/** Starts a family for a new sign-in, and forgets the account's families that can no longer be used. */
	@Transactional
	SignedIn start(Account account) {
		var now = clock.instant();
		jdbc.sql("""
				delete from refresh_family f where f.account_id = :account and (f.revoked_at is not null
				    or not exists (select 1 from refresh_token t where t.family_id = f.id and t.expires_at > :now))
				""").param("account", account.id()).param("now", timestamp(now)).update();
		var family = UUID.randomUUID();
		jdbc.sql("insert into refresh_family (id, account_id) values (:id, :account)")
			.param("id", family).param("account", account.id()).update();
		return signedIn(account, issue(family, now));
	}

	/** @return a new access token and a successor, or empty when the token cannot be used */
	@Transactional
	Optional<SignedIn> rotate(String presented) {
		var hash = hash(presented);
		var familyId = jdbc.sql("select family_id from refresh_token where hash = :hash").param("hash", hash)
			.query(UUID.class).optional();
		if (familyId.isEmpty()) {
			return Optional.empty();
		}
		// Every rotation of a family waits here for the one before it, so each sees the last one's result.
		var family = jdbc.sql("select account_id, revoked_at is not null as revoked from refresh_family where id = :id for update")
			.param("id", familyId.get())
			.query((row, n) -> new Family(familyId.get(), row.getObject("account_id", UUID.class), row.getBoolean("revoked")))
			.optional();
		var stored = family.flatMap(locked -> jdbc.sql("select expires_at, rotated_at from refresh_token where hash = :hash")
			.param("hash", hash)
			.query((row, n) -> new StoredRefreshToken(instant(row.getObject("expires_at", OffsetDateTime.class)),
					instant(row.getObject("rotated_at", OffsetDateTime.class)), locked.revoked()))
			.optional());
		// Both gone if a sign-in of the same account forgot the family in the meantime.
		if (stored.isEmpty()) {
			return Optional.empty();
		}
		var now = clock.instant();
		return switch (stored.get().judge(now, properties.reuseGrace())) {
			case ROTATE -> {
				jdbc.sql("update refresh_token set rotated_at = :now where hash = :hash")
					.param("now", timestamp(now)).param("hash", hash).update();
				yield successor(family.get(), now);
			}
			case REISSUE -> successor(family.get(), now);
			case REVOKE_FAMILY -> {
				revoke(family.get().id(), now);
				yield Optional.empty();
			}
			case REFUSE -> Optional.empty();
		};
	}

	/** Revokes the family of the token, if it is one. */
	@Transactional
	void signOut(String presented) {
		jdbc.sql("select family_id from refresh_token where hash = :hash").param("hash", hash(presented))
			.query(UUID.class).optional().ifPresent(family -> revoke(family, clock.instant()));
	}

	private Optional<SignedIn> successor(Family family, Instant now) {
		return accounts.findById(family.accountId()).map(account -> signedIn(account, issue(family.id(), now)));
	}

	private void revoke(UUID family, Instant now) {
		jdbc.sql("update refresh_family set revoked_at = :now where id = :id and revoked_at is null")
			.param("now", timestamp(now)).param("id", family).update();
	}

	private String issue(UUID family, Instant now) {
		var bytes = new byte[32];
		random.nextBytes(bytes);
		var token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
		jdbc.sql("insert into refresh_token (hash, family_id, expires_at) values (:hash, :family, :expires)")
			.param("hash", hash(token)).param("family", family)
			.param("expires", timestamp(now.plus(properties.lifetime()))).update();
		return token;
	}

	private SignedIn signedIn(Account account, String refreshToken) {
		return new SignedIn(access.issue(account.id(), account.role()), refreshToken, account.isDemo());
	}

	/** SHA-256 is enough: the token is 256 random bits, so there is no dictionary to try. */
	private static byte[] hash(String token) {
		try {
			return MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
		}
		catch (NoSuchAlgorithmException absent) {
			throw new IllegalStateException("Every Java runtime has SHA-256.", absent);
		}
	}

	private static OffsetDateTime timestamp(Instant instant) {
		return instant.atOffset(ZoneOffset.UTC);
	}

	private static Instant instant(OffsetDateTime timestamp) {
		return timestamp == null ? null : timestamp.toInstant();
	}

	private record Family(UUID id, UUID accountId, boolean revoked) {
	}

}

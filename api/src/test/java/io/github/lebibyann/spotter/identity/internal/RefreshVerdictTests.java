package io.github.lebibyann.spotter.identity.internal;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.lebibyann.spotter.identity.internal.StoredRefreshToken.Verdict;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** What a presented refresh token earns (D43). No Spring: the time arrives as an argument. */
class RefreshVerdictTests {

	private static final Instant NOW = Instant.parse("2026-12-23T10:00:00Z");
	private static final Duration GRACE = Duration.ofSeconds(30);
	private static final Instant LATER = NOW.plus(Duration.ofDays(1));

	@Test
	void aLiveTokenNotYetUsedIsRotated() {
		assertThat(new StoredRefreshToken(LATER, null, false).judge(NOW, GRACE)).isEqualTo(Verdict.ROTATE);
	}

	@Test
	void aTokenRotatedWithinTheGraceWindowGetsAnotherSuccessor() {
		var rotated = NOW.minus(GRACE).plusMillis(1);

		assertThat(new StoredRefreshToken(LATER, rotated, false).judge(NOW, GRACE)).isEqualTo(Verdict.REISSUE);
	}

	@Test
	void aTokenRotatedExactlyAtTheEndOfTheGraceWindowRevokesItsFamily() {
		var rotated = NOW.minus(GRACE);

		assertThat(new StoredRefreshToken(LATER, rotated, false).judge(NOW, GRACE)).isEqualTo(Verdict.REVOKE_FAMILY);
	}

	@Test
	void aTokenOfARevokedFamilyIsRefusedEvenWithinTheGraceWindow() {
		assertThat(new StoredRefreshToken(LATER, null, true).judge(NOW, GRACE)).isEqualTo(Verdict.REFUSE);
		assertThat(new StoredRefreshToken(LATER, NOW, true).judge(NOW, GRACE)).isEqualTo(Verdict.REFUSE);
	}

	@Test
	void aTokenIsRefusedFromTheInstantItExpires() {
		assertThat(new StoredRefreshToken(NOW, null, false).judge(NOW, GRACE)).isEqualTo(Verdict.REFUSE);
		assertThat(new StoredRefreshToken(NOW.plusMillis(1), null, false).judge(NOW, GRACE)).isEqualTo(Verdict.ROTATE);
	}

}

package io.github.lebibyann.spotter.identity.internal;

import java.time.Duration;
import java.time.Instant;

/**
 * A refresh token as stored, judged when it is presented again (D43). Pure: the time arrives as an
 * argument.
 *
 * @param rotatedAt when it was traded for a successor, or null while it has none
 * @param familyRevoked whether its family was revoked, by a sign-out or a reuse
 */
record StoredRefreshToken(Instant expiresAt, Instant rotatedAt, boolean familyRevoked) {

	enum Verdict {
		/** Trade it for a successor. */
		ROTATE,
		/**
		 * It was rotated a moment ago: another tab or request is refreshing with the same cookie. Give
		 * it a successor of its own, in the same family, so neither is signed out.
		 */
		REISSUE,
		/** It was rotated long ago, so someone kept a copy: revoke the whole family. */
		REVOKE_FAMILY,
		/** Expired or revoked. */
		REFUSE
	}

	Verdict judge(Instant now, Duration reuseGrace) {
		if (familyRevoked || !now.isBefore(expiresAt)) {
			return Verdict.REFUSE;
		}
		if (rotatedAt == null) {
			return Verdict.ROTATE;
		}
		return now.isBefore(rotatedAt.plus(reuseGrace)) ? Verdict.REISSUE : Verdict.REVOKE_FAMILY;
	}

}

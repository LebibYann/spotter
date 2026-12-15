package io.github.lebibyann.spotter.identity.internal;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.lebibyann.spotter.identity.internal.Subscription.Status;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** A subscription goes from pending to active or declined, and from active to ended; never back (D30). */
class SubscriptionLifecycleTests {

	private static final Instant REQUESTED = Instant.parse("2026-12-01T08:00:00Z");
	private static final Instant LATER = Instant.parse("2026-12-02T08:00:00Z");

	@Test
	void aPendingRequestStarts() {
		var subscription = pending();

		assertThat(subscription.start(LATER)).isTrue();
		assertThat(subscription.status()).isEqualTo(Status.ACTIVE);
		assertThat(subscription.startedAt()).isEqualTo(LATER);
	}

	@Test
	void aPendingRequestIsDeclinedAndStaysDeclined() {
		var subscription = pending();

		assertThat(subscription.decline(LATER)).isTrue();
		assertThat(subscription.start(LATER)).isFalse();
		assertThat(subscription.end(LATER)).isFalse();
		assertThat(subscription.status()).isEqualTo(Status.DECLINED);
		assertThat(subscription.declinedAt()).isEqualTo(LATER);
	}

	@Test
	void onlyAnActiveSubscriptionEnds() {
		var subscription = pending();
		assertThat(subscription.end(LATER)).isFalse();
		subscription.start(LATER);

		assertThat(subscription.end(LATER)).isTrue();
		assertThat(subscription.status()).isEqualTo(Status.ENDED);
		assertThat(subscription.endedAt()).isEqualTo(LATER);
		assertThat(subscription.start(LATER)).isFalse();
		assertThat(subscription.decline(LATER)).isFalse();
		assertThat(subscription.end(LATER)).isFalse();
	}

	private static Subscription pending() {
		return new Subscription(UUID.randomUUID(), UUID.randomUUID(), REQUESTED);
	}

}

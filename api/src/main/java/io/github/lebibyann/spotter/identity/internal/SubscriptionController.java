package io.github.lebibyann.spotter.identity.internal;

import io.github.lebibyann.spotter.identity.internal.Subscription.Status;
import io.github.lebibyann.spotter.identity.internal.SubscriptionService.SubscriptionView;
import io.github.lebibyann.spotter.shared.security.CurrentUser;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Subscriptions from both sides (D30). The athlete's and the coach's own routes carry no id of theirs (R1). */
@RestController
class SubscriptionController {

	private final SubscriptionService subscriptions;

	SubscriptionController(SubscriptionService subscriptions) {
		this.subscriptions = subscriptions;
	}

	@PostMapping("/api/v1/coaches/{coachId}/subscriptions")
	@ResponseStatus(HttpStatus.CREATED)
	SubscriptionView request(CurrentUser me, @PathVariable UUID coachId) {
		return subscriptions.request(me, coachId);
	}

	@GetMapping("/api/v1/coach/subscriptions")
	List<SubscriptionView> list(CurrentUser me, @RequestParam(required = false) Status status) {
		return subscriptions.list(me, status);
	}

	@PostMapping("/api/v1/coach/subscriptions/{id}/accept")
	SubscriptionView accept(CurrentUser me, @PathVariable UUID id) {
		return subscriptions.accept(me, id);
	}

	@PostMapping("/api/v1/coach/subscriptions/{id}/decline")
	SubscriptionView decline(CurrentUser me, @PathVariable UUID id) {
		return subscriptions.decline(me, id);
	}

	@PostMapping("/api/v1/subscriptions/{id}/end")
	SubscriptionView end(CurrentUser me, @PathVariable UUID id) {
		return subscriptions.end(me, id);
	}

	@GetMapping("/api/v1/athlete/subscription")
	SubscriptionView current(CurrentUser me) {
		return subscriptions.current(me);
	}

}

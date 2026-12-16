package io.github.lebibyann.spotter.identity.internal;

import io.github.lebibyann.spotter.identity.AccountView;
import io.github.lebibyann.spotter.identity.Coaches;
import io.github.lebibyann.spotter.identity.Roster;
import io.github.lebibyann.spotter.identity.SubscriptionEnded;
import io.github.lebibyann.spotter.identity.SubscriptionStarted;
import io.github.lebibyann.spotter.identity.internal.Subscription.Status;
import io.github.lebibyann.spotter.shared.security.CurrentUser;
import io.github.lebibyann.spotter.shared.security.Role;
import io.github.lebibyann.spotter.shared.web.ResourceNotFound;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.ErrorResponseException;

/**
 * Athletes request subscriptions, coaches accept or decline them, either side ends them (D30).
 *
 * <p>Every change locks the coach's account row, then the athlete's, before it reads the
 * subscriptions it depends on. The coach lock serializes the count against the maximum, so two
 * accepts at the maximum cannot both pass; the athlete lock keeps one coach at a time. Taking the
 * coach's lock first, always, rules out a deadlock between two changes.
 */
@Service
@Transactional(readOnly = true)
class SubscriptionService implements Roster {

	private final SubscriptionRepository subscriptions;
	private final AccountRepository accounts;
	private final Coaches coaches;
	private final JdbcClient jdbc;
	private final EntityManager entities;
	private final ApplicationEventPublisher events;
	private final Clock clock;

	SubscriptionService(SubscriptionRepository subscriptions, AccountRepository accounts, Coaches coaches,
			JdbcClient jdbc, EntityManager entities, ApplicationEventPublisher events, Clock clock) {
		this.subscriptions = subscriptions;
		this.accounts = accounts;
		this.coaches = coaches;
		this.jdbc = jdbc;
		this.entities = entities;
		this.events = events;
		this.clock = clock;
	}

	/** With auto-accept on, the request starts at once: the maximum was checked just before. */
	@Transactional
	SubscriptionView request(CurrentUser caller, UUID coachId) {
		requireRole(caller, Role.ATHLETE);
		if (!lock(coachId, Role.COACH) || !lock(caller.id(), Role.ATHLETE) || !sameWorld(coachId, caller.id())) {
			throw new ResourceNotFound();
		}
		if (subscriptions.existsByAthleteIdAndCoachIdAndStatusIn(caller.id(), coachId,
				List.of(Status.PENDING, Status.ACTIVE))) {
			throw conflict("You already asked this coach, or they already coach you.");
		}
		var settings = coaches.settingsOf(coachId);
		if (!settings.takesSubscriptions(activeAthletes(coachId))) {
			throw conflict("This coach takes no new athletes.");
		}
		var now = clock.instant();
		var subscription = subscriptions.save(new Subscription(caller.id(), coachId, now));
		if (settings.autoAccept()) {
			start(subscription, now);
		}
		return view(subscription);
	}

	List<SubscriptionView> list(CurrentUser caller, Status status) {
		requireRole(caller, Role.COACH);
		var found = status == null
			? subscriptions.findByCoachIdOrderByRequestedAtDesc(caller.id())
			: subscriptions.findByCoachIdAndStatusOrderByRequestedAtDesc(caller.id(), status);
		return views(found);
	}

	/** Accepting ignores whether the coach takes new requests; only the maximum holds. */
	@Transactional
	SubscriptionView accept(CurrentUser caller, UUID id) {
		requireRole(caller, Role.COACH);
		var subscription = locked(subscriptions.findByIdAndCoachId(id, caller.id()).orElseThrow(ResourceNotFound::new));
		requireStatus(subscription, Status.PENDING);
		var max = coaches.settingsOf(caller.id()).maxAthletes();
		if (max != null && activeAthletes(caller.id()) >= max) {
			throw conflict("You already coach your maximum of " + max + " athletes.");
		}
		start(subscription, clock.instant());
		return view(subscription);
	}

	@Transactional
	SubscriptionView decline(CurrentUser caller, UUID id) {
		requireRole(caller, Role.COACH);
		var subscription = locked(subscriptions.findByIdAndCoachId(id, caller.id()).orElseThrow(ResourceNotFound::new));
		requireStatus(subscription, Status.PENDING);
		subscription.decline(clock.instant());
		return view(subscription);
	}

	/** Either side ends it. Anyone else gets 404, as for a missing subscription (R1). */
	@Transactional
	SubscriptionView end(CurrentUser caller, UUID id) {
		var subscription = subscriptions.findById(id)
			.filter(found -> caller.role() == Role.COACH && found.coachId().equals(caller.id())
				|| caller.role() == Role.ATHLETE && found.athleteId().equals(caller.id()))
			.map(this::locked)
			.orElseThrow(ResourceNotFound::new);
		requireStatus(subscription, Status.ACTIVE);
		end(subscription, clock.instant());
		return view(subscription);
	}

	/** The active subscription, or else the latest pending request. */
	SubscriptionView current(CurrentUser caller) {
		requireRole(caller, Role.ATHLETE);
		return subscriptions.findByAthleteIdAndStatus(caller.id(), Status.ACTIVE)
			.or(() -> subscriptions.findFirstByAthleteIdAndStatusOrderByRequestedAtDesc(caller.id(), Status.PENDING))
			.map(this::view)
			.orElseThrow(ResourceNotFound::new);
	}

	@Override
	public boolean coaches(UUID coachId, UUID athleteId) {
		return subscriptions.existsByCoachIdAndAthleteIdAndStatus(coachId, athleteId, Status.ACTIVE);
	}

	@Override
	public List<AccountView> athletesOf(UUID coachId) {
		var ids = subscriptions.findByCoachIdAndStatusOrderByRequestedAtDesc(coachId, Status.ACTIVE).stream()
			.map(Subscription::athleteId).toList();
		return accounts.findAllById(ids).stream().map(Account::view)
			.sorted(Comparator.comparing(AccountView::name).thenComparing(AccountView::id))
			.toList();
	}

	/** Ends the athlete's previous subscription first: one coach at a time (D30). */
	private void start(Subscription subscription, Instant now) {
		subscriptions.findByAthleteIdAndStatus(subscription.athleteId(), Status.ACTIVE)
			.ifPresent(previous -> end(previous, now));
		// Hibernate inserts and updates in its own order; the previous one must be ended in the
		// database before this one becomes active, or the one-active-per-athlete index refuses it.
		subscriptions.flush();
		subscription.start(now);
		subscriptions.flush();
		events.publishEvent(new SubscriptionStarted(subscription.id(), subscription.coachId(),
			subscription.athleteId(), now));
	}

	private void end(Subscription subscription, Instant now) {
		subscription.end(now);
		events.publishEvent(new SubscriptionEnded(subscription.id(), subscription.coachId(),
			subscription.athleteId(), now));
	}

	/** Locks both accounts, coach first, then reads the subscription again: it may have changed meanwhile. */
	private Subscription locked(Subscription subscription) {
		lock(subscription.coachId(), Role.COACH);
		lock(subscription.athleteId(), Role.ATHLETE);
		entities.refresh(subscription);
		return subscription;
	}

	/** @return whether an account with this id and role exists, now locked until the transaction ends */
	private boolean lock(UUID accountId, Role role) {
		return jdbc.sql("select id from account where id = :id and role = :role for update")
			.param("id", accountId).param("role", role.name())
			.query(UUID.class).optional().isPresent();
	}

	/**
	 * A demo account and a real one never meet (D41): every visitor shares the demo accounts, so a real
	 * athlete coached by the demo coach would show their data to anyone, and the demo reset would delete it.
	 */
	private boolean sameWorld(UUID coachId, UUID athleteId) {
		return jdbc.sql("select (select demo from account where id = :coach) = (select demo from account where id = :athlete)")
			.param("coach", coachId).param("athlete", athleteId)
			.query(Boolean.class).single();
	}

	private int activeAthletes(UUID coachId) {
		return Math.toIntExact(subscriptions.countByCoachIdAndStatus(coachId, Status.ACTIVE));
	}

	private SubscriptionView view(Subscription subscription) {
		return views(List.of(subscription)).getFirst();
	}

	private List<SubscriptionView> views(List<Subscription> found) {
		var ids = found.stream().flatMap(s -> Stream.of(s.coachId(), s.athleteId())).distinct().toList();
		Map<UUID, String> names = accounts.findAllById(ids).stream()
			.map(Account::view).collect(Collectors.toMap(AccountView::id, AccountView::name));
		return found.stream().map(s -> new SubscriptionView(s.id(), s.coachId(), names.get(s.coachId()),
			s.athleteId(), names.get(s.athleteId()), s.status(), s.requestedAt(), s.startedAt(), s.declinedAt(),
			s.endedAt())).toList();
	}

	private static void requireStatus(Subscription subscription, Status expected) {
		if (subscription.status() != expected) {
			throw conflict("This subscription is " + subscription.status().name().toLowerCase(Locale.ROOT) + ", not "
				+ expected.name().toLowerCase(Locale.ROOT) + ".");
		}
	}

	/** The role says nothing about any one subscription, so 403 reveals nothing (R1). */
	private static void requireRole(CurrentUser caller, Role role) {
		if (caller.role() != role) {
			throw new ErrorResponseException(HttpStatus.FORBIDDEN);
		}
	}

	private static ErrorResponseException conflict(String detail) {
		return new ErrorResponseException(HttpStatus.CONFLICT,
			ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, detail), null);
	}

	record SubscriptionView(UUID id, UUID coachId, String coachName, UUID athleteId, String athleteName,
			Status status, Instant requestedAt, Instant startedAt, Instant declinedAt, Instant endedAt) {
	}

}

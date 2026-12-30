package io.github.lebibyann.spotter.journal.internal;

import io.github.lebibyann.spotter.exercises.ExerciseCatalog;
import io.github.lebibyann.spotter.exercises.ExerciseType;
import io.github.lebibyann.spotter.exercises.ExerciseView;
import io.github.lebibyann.spotter.journal.Maxes;
import io.github.lebibyann.spotter.journal.SessionCorrected;
import io.github.lebibyann.spotter.journal.SessionLogged;
import io.github.lebibyann.spotter.journal.ShortSets;
import io.github.lebibyann.spotter.journal.internal.LoggedSession.PlannedTarget;
import io.github.lebibyann.spotter.journal.internal.ShortSet.Mark;
import io.github.lebibyann.spotter.programs.LoadIncrement;
import io.github.lebibyann.spotter.programs.LoadType;
import io.github.lebibyann.spotter.programs.PlanLogging;
import io.github.lebibyann.spotter.programs.PlannedSessionView;
import io.github.lebibyann.spotter.programs.PlannedSessionView.PlannedExerciseView;
import io.github.lebibyann.spotter.programs.Schedule;
import io.github.lebibyann.spotter.programs.TargetLoad;
import io.github.lebibyann.spotter.shared.web.ResourceNotFound;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.ErrorResponseException;

/**
 * An athlete's sessions with their computed loads (R3), and the logs of what they did (R4, R6). Every
 * query takes the athlete id, so another athlete's session answers 404 (R1).
 */
@Service
@Transactional(readOnly = true)
class SessionLogService implements ShortSets {

	// Only bounds one request; a month view needs 42 days.
	static final int MAX_DAYS = 92;

	private final Schedule schedule;
	private final PlanLogging plans;
	private final Maxes maxes;
	private final ExerciseCatalog catalog;
	private final LoggedSessionRepository logs;
	private final ApplicationEventPublisher events;
	private final Clock clock;

	SessionLogService(Schedule schedule, PlanLogging plans, Maxes maxes, ExerciseCatalog catalog,
			LoggedSessionRepository logs, ApplicationEventPublisher events, Clock clock) {
		this.schedule = schedule;
		this.plans = plans;
		this.maxes = maxes;
		this.catalog = catalog;
		this.logs = logs;
		this.events = events;
		this.clock = clock;
	}

	/** The athlete's planned sessions from {@code from} to {@code to}, both included, each with its log if any. */
	List<AthleteSession> sessions(UUID athleteId, LocalDate from, LocalDate to) {
		requireRange(from, to);
		return withLogs(athleteId, schedule.plannedFor(athleteId, from, to));
	}

	/** Like {@link #sessions}, with only the plans this coach assigned: another coach's stay private (R1). */
	List<AthleteSession> sessionsAssignedBy(UUID coachId, UUID athleteId, LocalDate from, LocalDate to) {
		requireRange(from, to);
		return withLogs(athleteId, schedule.assignedBy(coachId, athleteId)
			.stream()
			.filter(session -> !session.on().isBefore(from) && !session.on().isAfter(to))
			.toList());
	}

	private static void requireRange(LocalDate from, LocalDate to) {
		if (to.isBefore(from) || ChronoUnit.DAYS.between(from, to) >= MAX_DAYS) {
			throw badRequest("Ask for " + MAX_DAYS + " days at most, with to on or after from.");
		}
	}

	private List<AthleteSession> withLogs(UUID athleteId, List<PlannedSessionView> planned) {
		var logged = logs.findByAthleteIdAndPlannedSessionIdIn(athleteId,
				planned.stream().map(PlannedSessionView::id).toList())
			.stream()
			.collect(Collectors.toMap(LoggedSession::plannedSessionId, Function.identity()));
		// Whoever owns them: a coach's own exercise has a name for the athletes it is planned for (R1).
		var exercises = catalog.find(planned.stream()
			.flatMap(session -> session.exercises().stream())
			.map(PlannedExerciseView::exerciseId)
			.collect(Collectors.toSet()));
		var currentMax = new HashMap<UUID, Optional<BigDecimal>>();
		Function<UUID, Optional<BigDecimal>> maxOf = exerciseId -> currentMax.computeIfAbsent(exerciseId,
				id -> maxes.current(athleteId, id));
		return planned.stream()
			.map(session -> AthleteSession.of(session, exercises, maxOf, Optional.ofNullable(logged.get(session.id()))))
			.toList();
	}

	/** The same marks as {@link AthleteSession}: a log carries its own targets, so no max is read (R3, R9). */
	@Override
	public Set<UUID> marked(UUID athleteId, List<PlannedSessionView> planned) {
		var byId = planned.stream().collect(Collectors.toMap(PlannedSessionView::id, Function.identity()));
		return logs.findByAthleteIdAndPlannedSessionIdIn(athleteId, List.copyOf(byId.keySet()))
			.stream()
			.filter(log -> AthleteSession.of(byId.get(log.plannedSessionId()), Map.of(), exerciseId -> Optional.empty(),
					Optional.of(log))
				.exercises()
				.stream()
				.anyMatch(exercise -> !exercise.marks().isEmpty()))
			.map(LoggedSession::plannedSessionId)
			.collect(Collectors.toUnmodifiableSet());
	}

	/**
	 * Records what the athlete did for a planned session of their plan, linked to the version it follows
	 * now. The session then keeps that version (R2). A second log answers 409: change it with
	 * {@link #correct}.
	 */
	@Transactional
	LogView log(UUID athleteId, UUID plannedSessionId, List<LoggedSet> sets) {
		var now = clock.instant();
		// Waits for a publication in progress, so the log links to the version the session follows.
		var planned = plans.markLogged(athleteId, plannedSessionId, now).orElseThrow(ResourceNotFound::new);
		requirePlannedExercises(planned, sets);
		if (logs.existsByPlannedSessionId(plannedSessionId)) {
			throw alreadyLogged();
		}
		// Before the sets may raise a max (R4): the targets are those the athlete was given.
		var targets = planned.exercises().stream()
			.map(exercise -> new PlannedTarget(exercise.exerciseId(),
					Target.of(exercise, maxes.current(athleteId, exercise.exerciseId()))))
			.toList();
		LoggedSession log;
		try {
			log = logs.saveAndFlush(new LoggedSession(athleteId, planned, sets, targets, now));
		}
		catch (DataIntegrityViolationException simultaneousLog) {
			throw alreadyLogged();
		}
		considerSets(athleteId, log.id(), sets, now);
		events.publishEvent(new SessionLogged(athleteId, planned.id(), planned.programId(), planned.version(),
				setsLogged(sets), setsPlanned(planned), planned.on(), now));
		return LogView.of(log);
	}

	/** Replaces the logged sets until the correction window closes (R6). The log keeps its version (R2). */
	@Transactional
	LogView correct(UUID athleteId, UUID plannedSessionId, List<LoggedSet> sets) {
		var log = logs.findByAthleteIdAndPlannedSessionId(athleteId, plannedSessionId)
			.orElseThrow(ResourceNotFound::new);
		if (!CorrectionWindow.DEFAULT.allows(log.loggedAt(), clock)) {
			throw new ErrorResponseException(HttpStatus.CONFLICT, ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
					"This session was logged " + CorrectionWindow.DEFAULT.length().toHours()
							+ " hours ago or more, so it is locked."),
					null);
		}
		// A logged session no longer moves, so it is still planned on the day it was logged for (R2).
		var planned = schedule.plannedFor(athleteId, log.plannedOn(), log.plannedOn())
			.stream()
			.filter(session -> session.id().equals(plannedSessionId))
			.findFirst()
			.orElseThrow(ResourceNotFound::new);
		requirePlannedExercises(planned, sets);
		var now = clock.instant();
		log.correct(sets, now);
		// The first version's estimates go: only the corrected sets may raise the max (R4).
		maxes.dropEstimatesOf(log.id());
		considerSets(athleteId, log.id(), sets, now);
		events.publishEvent(new SessionCorrected(athleteId, plannedSessionId, setsLogged(sets), setsPlanned(planned),
				now));
		return LogView.of(log);
	}

	/** Each set of the log may raise the athlete's max (R4). */
	private void considerSets(UUID athleteId, UUID logId, List<LoggedSet> sets, Instant now) {
		var today = LocalDate.ofInstant(now, clock.getZone());
		sets.forEach(set -> maxes.considerSet(athleteId, logId, set.exerciseId(), set.kg(), set.reps(), today));
	}

	private static void requirePlannedExercises(PlannedSessionView planned, List<LoggedSet> sets) {
		var exercises = planned.exercises().stream().map(PlannedExerciseView::exerciseId).collect(Collectors.toSet());
		if (!sets.stream().allMatch(set -> exercises.contains(set.exerciseId()))) {
			throw badRequest("Each set's exercise must be one of the session's planned exercises.");
		}
	}

	/** A skipped set is recorded at 0 reps and does not count toward adherence (R5). */
	private static int setsLogged(List<LoggedSet> sets) {
		return (int) sets.stream().filter(set -> set.reps() > 0).count();
	}

	private static int setsPlanned(PlannedSessionView planned) {
		return planned.exercises().stream().mapToInt(PlannedExerciseView::sets).sum();
	}

	private static ErrorResponseException alreadyLogged() {
		return new ErrorResponseException(HttpStatus.CONFLICT, ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
				"This session is already logged. Correct it instead."), null);
	}

	private static ErrorResponseException badRequest(String detail) {
		return new ErrorResponseException(HttpStatus.BAD_REQUEST,
				ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail), null);
	}

	/**
	 * A planned session as the athlete and their coach see it: each load computed from the current max
	 * (R3), or, once logged, the target stored with the log, with what was done and how it fell short (R9).
	 * {@code title} and {@code note} are the coach's, or null.
	 */
	record AthleteSession(UUID id, UUID programId, int version, int week, int session, LocalDate on,
			boolean editedByHand, Integer movedToVersion, String title, String note, List<SessionExercise> exercises,
			LogView log) {

		static AthleteSession of(PlannedSessionView planned, Map<UUID, ExerciseView> library,
				Function<UUID, Optional<BigDecimal>> maxOf, Optional<LoggedSession> log) {
			var plannedExercises = planned.exercises();
			var setsLeft = log.map(found -> setsByExercise(found.sets())).orElse(Map.of());
			var exercises = new ArrayList<SessionExercise>();
			for (int i = 0; i < plannedExercises.size(); i++) {
				var exercise = plannedExercises.get(i);
				var exerciseId = exercise.exerciseId();
				var index = i;
				var target = log.map(found -> found.targetAt(index, exerciseId).orElseGet(() -> Target.notRecorded(exercise)))
					.orElseGet(() -> Target.of(exercise, maxOf.apply(exerciseId)));
				var done = log.map(found -> take(setsLeft.getOrDefault(exerciseId, new ArrayDeque<>()), exercise.sets(),
						plannedExercises.subList(index + 1, plannedExercises.size()).stream()
							.noneMatch(later -> later.exerciseId().equals(exerciseId))));
				exercises.add(SessionExercise.of(exercise, library.get(exerciseId), target, done));
			}
			return new AthleteSession(planned.id(), planned.programId(), planned.version(), planned.week(),
					planned.session(), planned.on(), planned.editedByHand(), planned.movedToVersion(), planned.title(),
					planned.note(), List.copyOf(exercises),
					log.map(LogView::of).orElse(null));
		}

		private static Map<UUID, Deque<LoggedSet>> setsByExercise(List<LoggedSet> sets) {
			var byExercise = new HashMap<UUID, Deque<LoggedSet>>();
			sets.forEach(set -> byExercise.computeIfAbsent(set.exerciseId(), id -> new ArrayDeque<>()).add(set));
			return byExercise;
		}

		// A set names only its exercise, so an exercise planned twice takes its planned count of sets in
		// order, and its last occurrence takes the rest.
		private static List<LoggedSet> take(Deque<LoggedSet> left, int planned, boolean last) {
			var taken = new ArrayList<LoggedSet>();
			while (!left.isEmpty() && (last || taken.size() < planned)) {
				taken.add(left.poll());
			}
			return taken;
		}

	}

	/**
	 * {@code name} and {@code type} are null once the coach has deleted the exercise. {@code done} is null
	 * until the session is logged; {@code marks} is then every way the exercise fell short (R9). {@code note}
	 * is the coach's, or null.
	 */
	record SessionExercise(UUID exerciseId, String name, ExerciseType type, int sets, int reps, int restSeconds,
			LoadType loadType, BigDecimal loadValue, String note, Target target, List<DoneSet> done, List<Mark> marks) {

		static SessionExercise of(PlannedExerciseView planned, ExerciseView exercise, Target target,
				Optional<List<LoggedSet>> logged) {
			var found = Optional.ofNullable(exercise);
			var done = logged.map(sets -> sets.stream().map(set -> DoneSet.of(set, target, planned.reps())).toList());
			var marks = done
				.map(sets -> List.copyOf(ShortSet.ofExercise(planned.sets(), sets.stream().map(DoneSet::marks).toList())))
				.orElse(List.<Mark>of());
			return new SessionExercise(planned.exerciseId(), found.map(ExerciseView::name).orElse(null),
					found.map(ExerciseView::type).orElse(null), planned.sets(), planned.reps(), planned.restSeconds(),
					planned.loadType(), planned.loadValue(), planned.note(), target, done.orElse(null), marks);
		}

	}

	/** One logged set of an exercise, with how it fell short of the target (R9). */
	record DoneSet(BigDecimal kg, int reps, BigDecimal rpe, List<Mark> marks) {

		static DoneSet of(LoggedSet set, Target target, int plannedReps) {
			return new DoneSet(set.kg(), set.reps(), set.rpe(), List.copyOf(ShortSet.of(target, plannedReps, set)));
		}

	}

	/**
	 * The load to aim for. {@code NO_MAX}: a % of max with no max on the exercise, so no load (R3).
	 * {@code NOT_RECORDED}: a % of max in a log made before targets were stored, so no load is guessed.
	 */
	record Target(Kind kind, BigDecimal value) {

		enum Kind {
			KG, RPE, NO_MAX, NOT_RECORDED
		}

		/** The target from the athlete's current max on the exercise (R3). */
		static Target of(PlannedExerciseView planned, Optional<BigDecimal> currentMax) {
			return switch (TargetLoad.of(planned.loadType(), planned.loadValue(), currentMax, LoadIncrement.DEFAULT)) {
				case TargetLoad.Kilograms kg -> new Target(Kind.KG, kg.kg());
				case TargetLoad.Rpe rpe -> new Target(Kind.RPE, rpe.rpe());
				case TargetLoad.CannotCompute none -> new Target(Kind.NO_MAX, null);
			};
		}

		/** The target of an older log: a load in kg or an RPE needs no max; a % of max would need the max of that day. */
		static Target notRecorded(PlannedExerciseView planned) {
			return switch (planned.loadType()) {
				case KG -> new Target(Kind.KG, planned.loadValue());
				case RPE -> new Target(Kind.RPE, planned.loadValue());
				case PERCENT_OF_MAX -> new Target(Kind.NOT_RECORDED, null);
			};
		}

	}

	/** A log, with the version it followed and when corrections stop (R6). */
	record LogView(UUID plannedSessionId, int version, List<LoggedSet> sets, Instant loggedAt, Instant correctedAt,
			Instant correctableUntil) {

		static LogView of(LoggedSession log) {
			return new LogView(log.plannedSessionId(), log.version(), log.sets(), log.loggedAt(), log.correctedAt(),
					CorrectionWindow.DEFAULT.closesAt(log.loggedAt()));
		}

	}

}

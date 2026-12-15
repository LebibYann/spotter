package io.github.lebibyann.spotter.identity.internal;

import io.github.lebibyann.spotter.identity.internal.Subscription.Status;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface SubscriptionRepository extends JpaRepository<Subscription, UUID> {

	Optional<Subscription> findByIdAndCoachId(UUID id, UUID coachId);

	Optional<Subscription> findByAthleteIdAndStatus(UUID athleteId, Status status);

	Optional<Subscription> findFirstByAthleteIdAndStatusOrderByRequestedAtDesc(UUID athleteId, Status status);

	List<Subscription> findByCoachIdOrderByRequestedAtDesc(UUID coachId);

	List<Subscription> findByCoachIdAndStatusOrderByRequestedAtDesc(UUID coachId, Status status);

	boolean existsByAthleteIdAndCoachIdAndStatusIn(UUID athleteId, UUID coachId, List<Status> statuses);

	boolean existsByCoachIdAndAthleteIdAndStatus(UUID coachId, UUID athleteId, Status status);

	long countByCoachIdAndStatus(UUID coachId, Status status);

}

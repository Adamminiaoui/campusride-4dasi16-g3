package tn.campusride.payment.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.campusride.payment.entity.ProcessedEvent;

import java.util.Optional;
import java.util.UUID;

/**
 * Repository Spring Data JPA pour l'entité {@link ProcessedEvent}.
 */
public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, Long> {

    Optional<ProcessedEvent> findByEventId(UUID eventId);

    boolean existsByEventId(UUID eventId);
}

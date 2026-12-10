package tn.campusride.payment.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.campusride.payment.entity.ProcessedEvent;
import tn.campusride.payment.repository.ProcessedEventRepository;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Service gérant l'idempotence des événements RabbitMQ via la table {@code processed_events}.
 */
@Service
public class ProcessedEventService {

    private final ProcessedEventRepository processedEventRepository;

    public ProcessedEventService(ProcessedEventRepository processedEventRepository) {
        this.processedEventRepository = processedEventRepository;
    }

    /**
     * Vérifie si un événement a déjà été traité.
     *
     * @param eventId identifiant unique de l'événement
     * @return {@code true} si l'événement existe déjà en base, {@code false} sinon
     */
    @Transactional(readOnly = true)
    public boolean isAlreadyProcessed(UUID eventId) {
        return processedEventRepository.existsByEventId(eventId);
    }

    /**
     * Enregistre un événement comme traité avec la date courante.
     * Si l'événement existe déjà, retourne l'enregistrement existant sans duplication.
     *
     * @param eventId   identifiant unique de l'événement
     * @param eventType type de l'événement (ex. BOOKING_CANCELLED, PAYMENT_COMPLETED)
     * @return l'entité {@link ProcessedEvent} persistée
     */
    @Transactional
    public ProcessedEvent save(UUID eventId, String eventType) {
        return processedEventRepository.findByEventId(eventId)
                .orElseGet(() -> processedEventRepository.save(
                        new ProcessedEvent(eventId, eventType, LocalDateTime.now())
                ));
    }
}

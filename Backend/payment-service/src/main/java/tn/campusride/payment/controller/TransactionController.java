package tn.campusride.payment.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tn.campusride.payment.dto.TransactionResponse;
import tn.campusride.payment.enums.TransactionType;
import tn.campusride.payment.service.TransactionService;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Contrôleur REST de consultation des transactions (lecture seule).
 */
@RestController
@PreAuthorize("hasRole('ADMIN')")
@RequestMapping("/api/transactions")
public class TransactionController {

    private final TransactionService transactionService;

    public TransactionController(TransactionService transactionService) {
        this.transactionService = transactionService;
    }

    @GetMapping
    public ResponseEntity<List<TransactionResponse>> findAll() {
        return ResponseEntity.ok(transactionService.findAll());
    }

    @GetMapping("/{id}")
    public ResponseEntity<TransactionResponse> findById(@PathVariable Long id) {
        return ResponseEntity.ok(transactionService.findById(id));
    }

    @GetMapping("/payment/{paymentId}")
    public ResponseEntity<List<TransactionResponse>> findByPayment(@PathVariable Long paymentId) {
        return ResponseEntity.ok(transactionService.findByPayment(paymentId));
    }

    @GetMapping("/type/{type}")
    public ResponseEntity<List<TransactionResponse>> findByType(@PathVariable TransactionType type) {
        return ResponseEntity.ok(transactionService.findByType(type));
    }

    @GetMapping("/date")
    public ResponseEntity<List<TransactionResponse>> findBetweenDates(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {
        return ResponseEntity.ok(transactionService.findBetweenDates(start, end));
    }
}

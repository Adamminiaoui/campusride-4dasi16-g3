package tn.userservice.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PaymentProfileServiceTest {

    @Test
    void aucunPaiement_noActivity() {
        assertEquals("NO_ACTIVITY", PaymentProfileService.financialStatus(0, 0));
    }

    @Test
    void troisPaiementsDontDeuxRembourses_watch() {
        assertEquals("WATCH", PaymentProfileService.financialStatus(3, 2));
    }

    @Test
    void quatrePaiementsDontDeuxRembourses_watchALaLimite() {
        assertEquals("WATCH", PaymentProfileService.financialStatus(4, 2));
    }

    @Test
    void quatrePaiementsSansRemboursement_normal() {
        assertEquals("NORMAL", PaymentProfileService.financialStatus(4, 0));
    }

    @Test
    void deuxPaiementsTousRembourses_normalCarMoinsDeTroisPaiements() {
        assertEquals("NORMAL", PaymentProfileService.financialStatus(2, 2));
    }
}
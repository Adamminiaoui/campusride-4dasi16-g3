package tn.campusride.booking.client.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Calls the REAL Payment service found in Eureka. Skipped unless PAYMENT_LIVE=true.
 * Booking does not register itself in Eureka during this test (no fake instance for the Gateway).
 * It writes test rows in Payment's database for booking ids 900001 (refused card) and 900002 (paid, then refunded).
 *   $env:PAYMENT_LIVE='true'; $env:INTERNAL_API_KEY='...'; mvn -pl Backend/booking-service test -Dtest=PaymentClientLiveTest
 */
@EnabledIfEnvironmentVariable(named = "PAYMENT_LIVE", matches = "true")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "eureka.client.register-with-eureka=false",
        "eureka.client.fetch-registry=true",
        "eureka.client.registry-fetch-interval-seconds=5"})
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class PaymentClientLiveTest {

    private static final long USER = Long.parseLong(System.getenv().getOrDefault("PAYMENT_LIVE_USER_ID", "1"));
    private static final long RIDE = 2L;
    private static final long DECLINED_BOOKING = 900001L;
    private static final long PAID_BOOKING = 900002L;

    @Autowired
    private PaymentClient payment;

    @Test
    @Order(1)
    void lookupOfAnUnknownBookingIsEmpty() {
        assertThat(payment.findByBooking(999_999_999L)).isEmpty();
    }

    @Test
    @Order(2)
    void cardEndingIn0002IsRefusedWith402() {
        assertThatThrownBy(() -> payment.pay(new PaymentCommand(DECLINED_BOOKING, USER, RIDE, new BigDecimal("5.00"), "4000000000000002")))
                .isInstanceOfSatisfying(PaymentException.class,
                        ex -> assertThat(ex.getReason()).isEqualTo(PaymentException.Reason.DECLINED));
    }

    @Test
    @Order(3)
    void payThenPayAgainThenRefundTwice() {
        PaymentCommand command = new PaymentCommand(PAID_BOOKING, USER, RIDE, new BigDecimal("5.00"), "4242424242424242");

        PaymentInfo first = payment.pay(command);
        assertThat(first.isPaid()).isTrue();
        assertThat(first.cardLast4()).isEqualTo("4242");
        System.out.println("LIVE pay        -> " + first);

        PaymentInfo again = payment.pay(command);
        assertThat(again.id()).isEqualTo(first.id());
        System.out.println("LIVE pay again  -> " + again);

        RefundInfo refund = payment.refund(PAID_BOOKING, "LIVE_TEST");
        System.out.println("LIVE refund     -> " + refund);
        RefundInfo repeat = payment.refund(PAID_BOOKING, "LIVE_TEST");
        System.out.println("LIVE refund x2  -> " + repeat);
        assertThat(repeat.alreadyRefunded()).isTrue();

        System.out.println("LIVE lookup     -> " + payment.findByBooking(PAID_BOOKING).orElseThrow());
    }
}

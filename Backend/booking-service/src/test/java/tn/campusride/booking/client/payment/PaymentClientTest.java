package tn.campusride.booking.client.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

import java.math.BigDecimal;
import java.net.SocketTimeoutException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tn.campusride.booking.client.payment.PaymentException.Reason;

/** PaymentClient against a simulated Payment that follows Payment's Swagger contract. */
class PaymentClientTest {

    private static final String BASE = "http://payment-service";
    private static final String KEY = "test-internal-key";
    private static final PaymentCommand COMMAND =
            new PaymentCommand(7L, 1L, 2L, new BigDecimal("10.00"), "4242424242424242");
    private static final String PAID = """
            {"id":31,"bookingId":7,"payerId":1,"amount":10.00,"cardLast4":"4242",
             "status":"COMPLETED","paymentDate":"2026-12-15T10:00:00","extraField":"ignored"}""";

    private MockRestServiceServer payment;
    private PaymentClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        payment = MockRestServiceServer.bindTo(builder).build();
        client = new PaymentClient(builder, BASE, KEY);
    }

    @Test
    void paySendsTheContractBodyAndKeyAndReturnsThePayment() {
        payment.expect(requestTo(BASE + "/internal/payments"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-Internal-Key", KEY))
                .andExpect(jsonPath("$.bookingId").value(7))
                .andExpect(jsonPath("$.userId").value(1))
                .andExpect(jsonPath("$.rideId").value(2))
                .andExpect(jsonPath("$.amount").value(10.00))
                .andExpect(jsonPath("$.cardNumber").value("4242424242424242"))
                .andRespond(withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON).body(PAID));

        PaymentInfo info = client.pay(COMMAND);

        assertThat(info.id()).isEqualTo(31L);
        assertThat(info.isPaid()).isTrue();
        assertThat(info.cardLast4()).isEqualTo("4242");
        payment.verify();
    }

    @Test
    void refusedCardGives402() {
        payment.expect(requestTo(BASE + "/internal/payments")).andRespond(withStatus(HttpStatus.PAYMENT_REQUIRED));
        assertReason(() -> client.pay(COMMAND), Reason.DECLINED, HttpStatus.PAYMENT_REQUIRED);
    }

    @Test
    void disabledAndUnknownPayersGive403And404() {
        payment.expect(requestTo(BASE + "/internal/payments")).andRespond(withStatus(HttpStatus.FORBIDDEN));
        assertReason(() -> client.pay(COMMAND), Reason.USER_DISABLED, HttpStatus.FORBIDDEN);
        payment.reset();
        payment.expect(requestTo(BASE + "/internal/payments")).andRespond(withStatus(HttpStatus.NOT_FOUND));
        assertReason(() -> client.pay(COMMAND), Reason.USER_NOT_FOUND, HttpStatus.NOT_FOUND);
    }

    @Test
    void alreadyPaidReturnsTheExistingPayment() {
        payment.expect(requestTo(BASE + "/internal/payments")).andRespond(withStatus(HttpStatus.CONFLICT));
        payment.expect(requestTo(BASE + "/internal/payments/booking/7"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("X-Internal-Key", KEY))
                .andRespond(withSuccess(PAID, MediaType.APPLICATION_JSON));

        assertThat(client.pay(COMMAND).id()).isEqualTo(31L);
        payment.verify();
    }

    @Test
    void timeoutThenFoundPaidReturnsThePayment() {
        payment.expect(requestTo(BASE + "/internal/payments")).andRespond(withException(new SocketTimeoutException("read timed out")));
        payment.expect(requestTo(BASE + "/internal/payments/booking/7")).andRespond(withSuccess(PAID, MediaType.APPLICATION_JSON));

        assertThat(client.pay(COMMAND).isPaid()).isTrue();
        payment.verify();
    }

    @Test
    void serverErrorThenNoPaymentMeansNothingWasCharged() {
        payment.expect(requestTo(BASE + "/internal/payments")).andRespond(withServerError());
        payment.expect(requestTo(BASE + "/internal/payments/booking/7")).andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertReason(() -> client.pay(COMMAND), Reason.UNAVAILABLE, HttpStatus.SERVICE_UNAVAILABLE);
        payment.verify();
    }

    @Test
    void timeoutAndNoAnswerToTheCheckIsUncertain() {
        payment.expect(requestTo(BASE + "/internal/payments")).andRespond(withException(new SocketTimeoutException("read timed out")));
        payment.expect(requestTo(BASE + "/internal/payments/booking/7")).andRespond(withException(new SocketTimeoutException("read timed out")));

        assertReason(() -> client.pay(COMMAND), Reason.UNCERTAIN, HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void wrongInternalKeyIsAServiceProblemNotAPassengerProblem() {
        payment.expect(requestTo(BASE + "/internal/payments")).andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        assertReason(() -> client.pay(COMMAND), Reason.UNAVAILABLE, HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void missingKeyNeverCallsPayment() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer untouched = MockRestServiceServer.bindTo(builder).build();
        PaymentClient noKey = new PaymentClient(builder, BASE, "");

        assertReason(() -> noKey.pay(COMMAND), Reason.UNAVAILABLE, HttpStatus.SERVICE_UNAVAILABLE);
        untouched.verify();
    }

    @Test
    void refundReportsARepeatedRefund() {
        payment.expect(requestTo(BASE + "/internal/payments/refund"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-Internal-Key", KEY))
                .andExpect(jsonPath("$.bookingId").value(7))
                .andExpect(jsonPath("$.reason").value("PASSENGER_CANCELLED"))
                .andRespond(withSuccess("""
                        {"id":9,"paymentId":31,"bookingId":7,"amount":10.00,"reason":"PASSENGER_CANCELLED",
                         "status":"REFUNDED","alreadyRefunded":true,"refundedAt":"2026-12-15T11:00:00Z"}""",
                        MediaType.APPLICATION_JSON));

        RefundInfo refund = client.refund(7L, "PASSENGER_CANCELLED");

        assertThat(refund.alreadyRefunded()).isTrue();
        assertThat(refund.amount()).isEqualByComparingTo("10.00");
        payment.verify();
    }

    @Test
    void refundWithoutPaymentAndRefundWhilePaymentIsDown() {
        payment.expect(requestTo(BASE + "/internal/payments/refund")).andRespond(withStatus(HttpStatus.NOT_FOUND));
        assertReason(() -> client.refund(7L, null), Reason.NO_PAYMENT, HttpStatus.NOT_FOUND);
        payment.reset();
        payment.expect(requestTo(BASE + "/internal/payments/refund")).andRespond(withException(new SocketTimeoutException("down")));
        assertReason(() -> client.refund(7L, null), Reason.UNAVAILABLE, HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void findByBookingReturnsEmptyWhenNeverPaid() {
        payment.expect(requestTo(BASE + "/internal/payments/booking/8")).andRespond(withStatus(HttpStatus.NOT_FOUND));
        assertThat(client.findByBooking(8L)).isEmpty();
    }

    @Test
    void theCardNumberNeverAppearsInLogs() {
        assertThat(COMMAND.toString()).doesNotContain("4242424242424242").contains("****4242");
        assertThat(new PaymentCommand(1L, 1L, 1L, BigDecimal.ONE, null).toString()).contains("****");
    }

    private static void assertReason(Runnable call, Reason reason, HttpStatus status) {
        assertThatThrownBy(call::run)
                .isInstanceOfSatisfying(PaymentException.class, ex -> {
                    assertThat(ex.getReason()).isEqualTo(reason);
                    assertThat(ex.getStatus()).isEqualTo(status);
                });
    }
}

package it.antonio.paymentmanager;

import it.antonio.paymentmanager.entity.Friend;
import it.antonio.paymentmanager.entity.Transaction;
import it.antonio.paymentmanager.entity.TransactionType;
import it.antonio.paymentmanager.repository.FriendRepository;
import it.antonio.paymentmanager.repository.PaymentRequestRepository;
import it.antonio.paymentmanager.repository.TransactionRepository;
import it.antonio.paymentmanager.scheduler.MonthlyFeeScheduler;
import it.antonio.paymentmanager.service.FriendService;
import it.antonio.paymentmanager.service.PaymentRequestService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PaymentFlowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private FriendRepository friendRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private PaymentRequestRepository paymentRequestRepository;

    @Autowired
    private FriendService friendService;

    @Autowired
    private PaymentRequestService paymentRequestService;

    @Autowired
    private MonthlyFeeScheduler monthlyFeeScheduler;

    @AfterEach
    void cleanUpNonAdminData() {
        paymentRequestRepository.deleteAll();
        transactionRepository.deleteAll();
        friendRepository.findAll().stream()
                .filter(f -> !f.isAdmin())
                .forEach(friendRepository::delete);
    }

    @Test
    void loginPreviewAndEndToEndPaymentRequestFlow() throws Exception {
        Friend admin = friendRepository.findByAdminTrue().get(0);

        // 1. Senza token -> 401
        mockMvc.perform(get("/api/me"))
                .andExpect(status().isUnauthorized());

        // 2. Login Admin con Nome + Password
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Antonio\", \"password\": \"admin123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.admin").value(true))
                .andExpect(jsonPath("$.token").isNotEmpty());

        // 3. Login con password errata -> 400
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Antonio\", \"password\": \"sbagliata\"}"))
                .andExpect(status().isBadRequest());

        // 4. Creazione amico senza Telegram con PIN personalizzato
        Friend marco = friendService.createFriend("Marco", null, new BigDecimal("-7.00"), "4321");
        assertThat(marco.getTelegramUserId()).isNull();
        assertThat(marco.hasTelegram()).isFalse();

        // 5. Login amico (case-insensitive)
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"marco\", \"password\": \"4321\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.admin").value(false))
                .andExpect(jsonPath("$.name").value("Marco"));

        // 6. Amico invia richiesta pagamento da 7.00€
        mockMvc.perform(post("/api/me/payment-requests")
                        .header("X-Access-Token", marco.getAccessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 7.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.friendName").value("Marco"));

        // 7. Amico legge /api/me con richiesta PENDING (verifica nessuna LazyInitializationException!)
        mockMvc.perform(get("/api/me").header("X-Access-Token", marco.getAccessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pendingRequests[0].friendName").value("Marco"));

        // 8. Admin usa anteprima "Vedi come amico" su Marco (con richiesta PENDING attiva)
        mockMvc.perform(get("/api/admin/friends/" + marco.getId() + "/preview")
                        .header("X-Access-Token", admin.getAccessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Marco"))
                .andExpect(jsonPath("$.balance").value(-7.00))
                .andExpect(jsonPath("$.pendingRequests[0].friendName").value("Marco"));

        // 9. Amico tenta di accedere ad area admin -> 403
        mockMvc.perform(get("/api/admin/overview").header("X-Access-Token", marco.getAccessToken()))
                .andExpect(status().isForbidden());

        Long requestId = paymentRequestService.getPendingRequestsForFriend(marco.getId()).get(0).getId();

        // 10. Admin legge overview (con richiesta PENDING) e approva
        mockMvc.perform(get("/api/admin/overview").header("X-Access-Token", admin.getAccessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pendingRequests[0].id").value(requestId))
                .andExpect(jsonPath("$.pendingRequests[0].friendName").value("Marco"));

        mockMvc.perform(post("/api/admin/payment-requests/" + requestId + "/approve")
                        .header("X-Access-Token", admin.getAccessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        // 11. Seconda approvazione bloccata -> 409 Conflict
        mockMvc.perform(post("/api/admin/payment-requests/" + requestId + "/approve")
                        .header("X-Access-Token", admin.getAccessToken()))
                .andExpect(status().isConflict());

        // 12. Saldo aggiornato a 0.00 e transazioni coerenti
        Friend updatedMarco = friendService.getById(marco.getId());
        assertThat(updatedMarco.getBalance()).isEqualByComparingTo("0.00");

        List<Transaction> txs = transactionRepository.findTop5ByFriendIdOrderByDateDesc(marco.getId());
        assertThat(txs).extracting(Transaction::getType)
                .containsExactlyInAnyOrder(TransactionType.ADJUSTMENT, TransactionType.PAYMENT);
    }

    @Test
    void inactiveDebtorIsStillFoundForReminders() {
        Friend exMember = friendService.createFriend("ExMembro", null, new BigDecimal("-10.50"), "1234");
        friendService.setActive(exMember.getId(), false);

        List<Friend> debtors = friendRepository.findByBalanceLessThan(BigDecimal.ZERO);
        assertThat(debtors).extracting(Friend::getName).contains("ExMembro");
    }

    @Test
    void updateRemindDeleteAndMonthlyFeeIdempotency() throws Exception {
        Friend admin = friendRepository.findByAdminTrue().get(0);
        Friend luca = friendService.createFriend("Luca", null, new BigDecimal("-3.50"), "1234");

        // Modifica nome + aggiunta ID Telegram
        mockMvc.perform(put("/api/admin/friends/" + luca.getId())
                        .header("X-Access-Token", admin.getAccessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Luca Rossi\", \"telegramUserId\": 999888777}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Luca Rossi"))
                .andExpect(jsonPath("$.hasTelegram").value(true));

        // Sollecito manuale
        mockMvc.perform(post("/api/admin/friends/" + luca.getId() + "/remind")
                        .header("X-Access-Token", admin.getAccessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("sent"));

        // Simulazione mese precedente: forziamo lastChargedMonth = null -> addebita una sola volta
        Friend reloaded = friendService.getById(luca.getId());
        reloaded.setLastChargedMonth(null);
        friendRepository.save(reloaded);

        MonthlyFeeScheduler.MonthlyFeeRunResult run1 = monthlyFeeScheduler.processMonthlyFeeIdempotent();
        assertThat(run1.chargedCount()).isEqualTo(1);
        assertThat(run1.skippedCount()).isEqualTo(0);

        MonthlyFeeScheduler.MonthlyFeeRunResult run2 = monthlyFeeScheduler.processMonthlyFeeIdempotent();
        assertThat(run2.chargedCount()).isEqualTo(0);
        assertThat(run2.skippedCount()).isEqualTo(1);

        // Non si può eliminare l'admin -> 400
        mockMvc.perform(delete("/api/admin/friends/" + admin.getId())
                        .header("X-Access-Token", admin.getAccessToken()))
                .andExpect(status().isBadRequest());

        // Eliminazione definitiva di Luca (anche se ha transazioni collegate!) -> 200
        mockMvc.perform(delete("/api/admin/friends/" + luca.getId())
                        .header("X-Access-Token", admin.getAccessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("deleted"));

        assertThat(friendRepository.findById(luca.getId())).isEmpty();
    }

    @Test
    void blocksSecondPendingPaymentRequestUntilResolved() throws Exception {
        Friend admin = friendRepository.findByAdminTrue().get(0);
        Friend giulia = friendService.createFriend("Giulia", null, new BigDecimal("-7.00"), "5678");

        // 1. Prima richiesta -> 200 OK
        mockMvc.perform(post("/api/me/payment-requests")
                        .header("X-Access-Token", giulia.getAccessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 3.50}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));

        // 2. Seconda richiesta mentre la prima è ancora PENDING -> 409 Conflict
        mockMvc.perform(post("/api/me/payment-requests")
                        .header("X-Access-Token", giulia.getAccessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 3.50}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Hai già una richiesta di pagamento in attesa di conferma da Antonio."));

        assertThat(paymentRequestService.getPendingRequestsForFriend(giulia.getId())).hasSize(1);

        // 3. Dopo il rifiuto (o approvazione) della prima richiesta, l'utente può inviarne una nuova -> 200 OK
        Long firstRequestId = paymentRequestService.getPendingRequestsForFriend(giulia.getId()).get(0).getId();
        mockMvc.perform(post("/api/admin/payment-requests/" + firstRequestId + "/reject")
                        .header("X-Access-Token", admin.getAccessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));

        mockMvc.perform(post("/api/me/payment-requests")
                        .header("X-Access-Token", giulia.getAccessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 7.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));

        assertThat(paymentRequestService.getPendingRequestsForFriend(giulia.getId())).hasSize(1);
    }
}

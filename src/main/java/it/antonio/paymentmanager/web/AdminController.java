package it.antonio.paymentmanager.web;

import it.antonio.paymentmanager.entity.Friend;
import it.antonio.paymentmanager.entity.PaymentRequest;
import it.antonio.paymentmanager.scheduler.MonthlyFeeScheduler;
import it.antonio.paymentmanager.service.FriendService;
import it.antonio.paymentmanager.service.NotificationService;
import it.antonio.paymentmanager.service.PaymentRequestService;
import it.antonio.paymentmanager.service.PaymentService;
import it.antonio.paymentmanager.service.WebPushService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final TokenAuthHelper authHelper;
    private final FriendService friendService;
    private final PaymentService paymentService;
    private final PaymentRequestService paymentRequestService;
    private final WebPushService webPushService;
    private final NotificationService notificationService;
    private final MonthlyFeeScheduler monthlyFeeScheduler;

    @Value("${app.payment.info}")
    private String paymentInfo;

    @Value("${app.spotify.monthly-fee}")
    private BigDecimal monthlyFee;

    @GetMapping("/overview")
    public ApiDtos.AdminOverviewResponse getOverview(HttpServletRequest request) {
        authHelper.requireAdmin(request);

        List<Friend> allFriends = friendService.getAllFriends();
        BigDecimal totalDebt = allFriends.stream()
                .filter(f -> !f.isAdmin())
                .map(Friend::getBalance)
                .filter(b -> b.compareTo(BigDecimal.ZERO) < 0)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .abs();

        long activeMembers = allFriends.stream()
                .filter(f -> !f.isAdmin() && f.isActive())
                .count();

        List<ApiDtos.FriendSummaryDto> friendDtos = allFriends.stream()
                .filter(f -> !f.isAdmin())
                .map(f -> ApiDtos.FriendSummaryDto.from(f, webPushService.hasSubscription(f.getId())))
                .toList();

        List<ApiDtos.PaymentRequestDto> pendingRequests = paymentRequestService.getPendingRequests()
                .stream()
                .map(ApiDtos.PaymentRequestDto::from)
                .toList();

        return new ApiDtos.AdminOverviewResponse(totalDebt, activeMembers, friendDtos, pendingRequests);
    }

    @GetMapping("/friends/{id}/preview")
    public ApiDtos.MeResponse previewFriend(
            HttpServletRequest request,
            @PathVariable Long id) {
        authHelper.requireAdmin(request);
        Friend friend = friendService.getById(id);

        List<ApiDtos.TransactionDto> transactions = friendService.getRecentTransactions(friend.getId(), 20)
                .stream()
                .map(ApiDtos.TransactionDto::from)
                .toList();

        List<ApiDtos.PaymentRequestDto> pending = paymentRequestService.getPendingRequestsForFriend(friend.getId())
                .stream()
                .map(ApiDtos.PaymentRequestDto::from)
                .toList();

        return new ApiDtos.MeResponse(
                friend.getId(),
                friend.getName(),
                friend.getBalance(),
                friend.isActive(),
                false,
                paymentInfo,
                monthlyFee,
                webPushService.isConfigured(),
                webPushService.hasSubscription(friend.getId()),
                transactions,
                pending
        );
    }

    @PostMapping("/friends")
    public ApiDtos.FriendSummaryDto createFriend(
            HttpServletRequest request,
            @RequestBody ApiDtos.CreateFriendBody body) {
        authHelper.requireAdmin(request);
        if (body == null) {
            throw new IllegalArgumentException("Dati utente mancanti");
        }
        Friend created = friendService.createFriend(body.name(), body.telegramUserId(), body.initialBalance(), body.password());
        notificationService.notifyFriend(created, "Benvenuto su SpotiPay",
                "🎉 Ciao " + created.getName() + ", Antonio ti ha aggiunto al gestore quote Spotify!");
        return ApiDtos.FriendSummaryDto.from(created, false);
    }

    @PostMapping("/friends/{id}/payments")
    public ApiDtos.FriendSummaryDto registerPayment(
            HttpServletRequest request,
            @PathVariable Long id,
            @RequestBody ApiDtos.AmountBody body) {
        authHelper.requireAdmin(request);
        if (body == null || body.amount() == null) {
            throw new IllegalArgumentException("Inserisci un importo valido");
        }
        Friend updated = paymentService.registerPaymentByFriendId(id, body.amount());
        notificationService.notifyFriend(updated, "Pagamento registrato",
                "💰 Antonio ha registrato un tuo pagamento di " + body.amount() + "€. Nuovo saldo: " + updated.getBalance() + "€.");
        return ApiDtos.FriendSummaryDto.from(updated, webPushService.hasSubscription(updated.getId()));
    }

    @PutMapping("/friends/{id}/balance")
    public ApiDtos.FriendSummaryDto updateBalance(
            HttpServletRequest request,
            @PathVariable Long id,
            @RequestBody ApiDtos.UpdateBalanceBody body) {
        authHelper.requireAdmin(request);
        if (body == null || body.balance() == null) {
            throw new IllegalArgumentException("Inserisci un saldo valido");
        }
        Friend updated = friendService.setBalance(id, body.balance());
        notificationService.notifyFriend(updated, "Saldo aggiornato",
                "✅ Il tuo saldo è stato aggiornato da Antonio a " + body.balance() + "€.");
        return ApiDtos.FriendSummaryDto.from(updated, webPushService.hasSubscription(updated.getId()));
    }

    @PatchMapping("/friends/{id}/active")
    public ApiDtos.FriendSummaryDto updateActive(
            HttpServletRequest request,
            @PathVariable Long id,
            @RequestBody ApiDtos.UpdateActiveBody body) {
        authHelper.requireAdmin(request);
        if (body == null) {
            throw new IllegalArgumentException("Stato active mancante");
        }
        Friend updated = friendService.setActive(id, body.active());
        if (body.active()) {
            notificationService.notifyFriend(updated, "Account riattivato",
                    "✅ Sei stato reinserito da Antonio nella lista Spotify.");
        }
        return ApiDtos.FriendSummaryDto.from(updated, webPushService.hasSubscription(updated.getId()));
    }

    @PutMapping("/friends/{id}/password")
    public Map<String, String> updatePassword(
            HttpServletRequest request,
            @PathVariable Long id,
            @RequestBody ApiDtos.UpdatePasswordBody body) {
        authHelper.requireAdmin(request);
        if (body == null || body.password() == null) {
            throw new IllegalArgumentException("Inserisci la nuova password/PIN");
        }
        friendService.updatePassword(id, body.password());
        return Map.of("status", "updated");
    }

    @PutMapping("/friends/{id}")
    public ApiDtos.FriendSummaryDto updateFriend(
            HttpServletRequest request,
            @PathVariable Long id,
            @RequestBody ApiDtos.UpdateFriendBody body) {
        authHelper.requireAdmin(request);
        if (body == null) {
            throw new IllegalArgumentException("Dati utente mancanti");
        }
        Friend updated = friendService.updateFriend(id, body.name(), body.telegramUserId());
        return ApiDtos.FriendSummaryDto.from(updated, webPushService.hasSubscription(updated.getId()));
    }

    @DeleteMapping("/friends/{id}")
    public Map<String, String> deleteFriend(
            HttpServletRequest request,
            @PathVariable Long id) {
        authHelper.requireAdmin(request);
        friendService.deleteFriend(id);
        return Map.of("status", "deleted");
    }

    @PostMapping("/friends/{id}/remind")
    public Map<String, String> remindFriend(
            HttpServletRequest request,
            @PathVariable Long id) {
        authHelper.requireAdmin(request);
        Friend friend = friendService.getById(id);
        String title;
        String msg;
        if (friend.getBalance().compareTo(BigDecimal.ZERO) < 0) {
            title = "🔔 Sollecito SpotiPay";
            msg = "Ciao " + friend.getName() + ", il tuo saldo Spotify è in rosso di "
                    + friend.getBalance().abs() + "€. Apri SpotiPay per rimetterti in pari!";
        } else {
            title = "🔔 Avviso SpotiPay";
            msg = "Ciao " + friend.getName() + ", il tuo saldo attuale su SpotiPay è "
                    + friend.getBalance() + "€ (sei in pari!).";
        }
        notificationService.notifyFriend(friend, title, msg);
        return Map.of("status", "sent");
    }

    @PostMapping("/monthly-fee/run")
    public MonthlyFeeScheduler.MonthlyFeeRunResult runMonthlyFee(HttpServletRequest request) {
        authHelper.requireAdmin(request);
        return monthlyFeeScheduler.processMonthlyFeeIdempotent();
    }

    @PostMapping("/payment-requests/{id}/approve")
    public ApiDtos.PaymentRequestDto approvePaymentRequest(
            HttpServletRequest request,
            @PathVariable Long id) {
        authHelper.requireAdmin(request);
        PaymentRequest resolved = paymentRequestService.approveRequest(id);
        return ApiDtos.PaymentRequestDto.from(resolved);
    }

    @PostMapping("/payment-requests/{id}/reject")
    public ApiDtos.PaymentRequestDto rejectPaymentRequest(
            HttpServletRequest request,
            @PathVariable Long id) {
        authHelper.requireAdmin(request);
        PaymentRequest resolved = paymentRequestService.rejectRequest(id);
        return ApiDtos.PaymentRequestDto.from(resolved);
    }
}

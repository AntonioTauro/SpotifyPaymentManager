package it.antonio.paymentmanager.web;

import it.antonio.paymentmanager.entity.Friend;
import it.antonio.paymentmanager.entity.PaymentRequest;
import it.antonio.paymentmanager.service.FriendService;
import it.antonio.paymentmanager.service.PaymentRequestService;
import it.antonio.paymentmanager.service.WebPushService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/me")
@RequiredArgsConstructor
public class MeController {

    private final TokenAuthHelper authHelper;
    private final FriendService friendService;
    private final PaymentRequestService paymentRequestService;
    private final WebPushService webPushService;

    @Value("${app.payment.info}")
    private String paymentInfo;

    @Value("${app.spotify.monthly-fee}")
    private BigDecimal monthlyFee;

    @GetMapping
    public ApiDtos.MeResponse getMe(HttpServletRequest request) {
        Friend friend = authHelper.requireAuthenticated(request);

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
                friend.isAdmin(),
                paymentInfo,
                monthlyFee,
                webPushService.isConfigured(),
                webPushService.hasSubscription(friend.getId()),
                transactions,
                pending
        );
    }

    @PostMapping("/payment-requests")
    public ApiDtos.PaymentRequestDto createPaymentRequest(
            HttpServletRequest request,
            @RequestBody ApiDtos.AmountBody body) {
        Friend friend = authHelper.requireAuthenticated(request);
        if (body == null || body.amount() == null) {
            throw new IllegalArgumentException("Inserisci un importo valido");
        }
        PaymentRequest created = paymentRequestService.createRequest(friend.getId(), body.amount());
        return ApiDtos.PaymentRequestDto.from(created);
    }

    @PutMapping("/password")
    public Map<String, String> changeOwnPassword(
            HttpServletRequest request,
            @RequestBody ApiDtos.ChangeOwnPasswordBody body) {
        Friend friend = authHelper.requireAuthenticated(request);
        if (body == null) {
            throw new IllegalArgumentException("Compila tutti i campi");
        }
        Friend updated = friendService.changeOwnPassword(friend.getId(), body.currentPassword(), body.newPassword());
        return Map.of("token", updated.getAccessToken());
    }
}

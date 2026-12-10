package it.antonio.paymentmanager.service;

import it.antonio.paymentmanager.entity.Friend;
import it.antonio.paymentmanager.entity.PaymentRequest;
import it.antonio.paymentmanager.entity.PaymentRequestStatus;
import it.antonio.paymentmanager.repository.PaymentRequestRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PaymentRequestService {

    private final PaymentRequestRepository paymentRequestRepository;
    private final FriendService friendService;
    private final PaymentService paymentService;
    private final NotificationService notificationService;

    @Transactional
    public PaymentRequest createRequest(Long friendId, BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("L'importo deve essere maggiore di zero");
        }
        Friend friend = friendService.getByIdForUpdate(friendId);

        if (paymentRequestRepository.countByFriendIdAndStatus(friendId, PaymentRequestStatus.PENDING) > 0) {
            throw new IllegalStateException("Hai già una richiesta di pagamento in attesa di conferma da Antonio.");
        }

        PaymentRequest request = PaymentRequest.builder()
                .friend(friend)
                .amount(amount)
                .status(PaymentRequestStatus.PENDING)
                .createdAt(LocalDateTime.now())
                .build();
        PaymentRequest saved = paymentRequestRepository.save(request);

        notificationService.notifyAdminsNewPaymentRequest(saved.getId(), friend, amount);
        return saved;
    }

    @Transactional
    public PaymentRequest approveRequest(Long requestId) {
        PaymentRequest request = paymentRequestRepository.findById(requestId)
                .orElseThrow(() -> new IllegalArgumentException("Richiesta di pagamento non trovata"));

        if (request.getStatus() != PaymentRequestStatus.PENDING) {
            throw new IllegalStateException("Questa richiesta è già stata gestita (" + request.getStatus() + ")");
        }

        Friend friend = request.getFriend();
        paymentService.registerPaymentByFriendId(friend.getId(), request.getAmount());

        request.setStatus(PaymentRequestStatus.APPROVED);
        request.setResolvedAt(LocalDateTime.now());
        PaymentRequest saved = paymentRequestRepository.save(request);

        notificationService.notifyFriend(
                friend,
                "Pagamento confermato",
                "🎉 Antonio ha confermato il tuo pagamento di " + request.getAmount() + "€! Il tuo saldo è stato aggiornato."
        );
        return saved;
    }

    @Transactional
    public PaymentRequest rejectRequest(Long requestId) {
        PaymentRequest request = paymentRequestRepository.findById(requestId)
                .orElseThrow(() -> new IllegalArgumentException("Richiesta di pagamento non trovata"));

        if (request.getStatus() != PaymentRequestStatus.PENDING) {
            throw new IllegalStateException("Questa richiesta è già stata gestita (" + request.getStatus() + ")");
        }

        request.setStatus(PaymentRequestStatus.REJECTED);
        request.setResolvedAt(LocalDateTime.now());
        PaymentRequest saved = paymentRequestRepository.save(request);

        Friend friend = request.getFriend();
        notificationService.notifyFriend(
                friend,
                "Pagamento non confermato",
                "⚠️ Il tuo pagamento di " + request.getAmount() + "€ non è stato confermato da Antonio. Controlla o contattalo in privato."
        );
        return saved;
    }

    @Transactional(readOnly = true)
    public List<PaymentRequest> getPendingRequests() {
        return paymentRequestRepository.findByStatusOrderByCreatedAtDesc(PaymentRequestStatus.PENDING);
    }

    @Transactional(readOnly = true)
    public List<PaymentRequest> getPendingRequestsForFriend(Long friendId) {
        return paymentRequestRepository.findByFriendIdAndStatusOrderByCreatedAtDesc(friendId, PaymentRequestStatus.PENDING);
    }

    @Transactional
    public void deleteByFriendId(Long friendId) {
        paymentRequestRepository.deleteByFriendId(friendId);
    }
}

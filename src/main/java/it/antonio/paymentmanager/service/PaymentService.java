package it.antonio.paymentmanager.service;

import it.antonio.paymentmanager.entity.Friend;
import it.antonio.paymentmanager.entity.TransactionType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class PaymentService {
    private final FriendService friendService;
    private final TransactionService transactionService;

    @Transactional
    public Friend registerPayment(Long telegramUserId, BigDecimal amount) {
        Friend friend = friendService.findByTelegramUserId(telegramUserId)
                .orElseThrow(() -> new IllegalArgumentException("Utente non trovato nel database"));
        return applyPayment(friend, amount);
    }

    @Transactional
    public Friend registerPaymentByFriendId(Long friendId, BigDecimal amount) {
        Friend friend = friendService.getById(friendId);
        return applyPayment(friend, amount);
    }

    private Friend applyPayment(Friend friend, BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("L'importo del pagamento deve essere maggiore di zero");
        }
        Friend saved = friendService.addToBalance(friend, amount);
        transactionService.recordTransaction(saved, amount, TransactionType.PAYMENT, LocalDateTime.now());
        return saved;
    }
}

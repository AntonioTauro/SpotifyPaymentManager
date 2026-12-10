package it.antonio.paymentmanager.service;

import it.antonio.paymentmanager.entity.Friend;
import it.antonio.paymentmanager.entity.Transaction;
import it.antonio.paymentmanager.entity.TransactionType;
import it.antonio.paymentmanager.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TransactionService {

    private final TransactionRepository transactionRepository;

    @Transactional
    public Transaction recordTransaction(Friend friend, BigDecimal amount, TransactionType type, LocalDateTime date) {
        Transaction transaction = Transaction.builder()
                .friend(friend)
                .amount(amount)
                .type(type)
                .date(date != null ? date : LocalDateTime.now())
                .build();
        return transactionRepository.save(transaction);
    }

    @Transactional(readOnly = true)
    public List<Transaction> getRecentTransactions(Long friendId, int limit) {
        if (limit <= 5) {
            return transactionRepository.findTop5ByFriendIdOrderByDateDesc(friendId);
        }
        return transactionRepository.findTop20ByFriendIdOrderByDateDesc(friendId);
    }

    @Transactional
    public void deleteByFriendId(Long friendId) {
        transactionRepository.deleteByFriendId(friendId);
    }
}

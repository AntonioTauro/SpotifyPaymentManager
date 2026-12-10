package it.antonio.paymentmanager.repository;

import it.antonio.paymentmanager.entity.Transaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TransactionRepository extends JpaRepository<Transaction, Long> {
    List<Transaction> findTop5ByFriendIdOrderByDateDesc(Long friendId);
    List<Transaction> findTop20ByFriendIdOrderByDateDesc(Long friendId);
    void deleteByFriendId(Long friendId);
}

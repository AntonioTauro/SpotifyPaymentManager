package it.antonio.paymentmanager.repository;

import it.antonio.paymentmanager.entity.PaymentRequest;
import it.antonio.paymentmanager.entity.PaymentRequestStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PaymentRequestRepository extends JpaRepository<PaymentRequest, Long> {

    @Override
    @EntityGraph(attributePaths = "friend")
    Optional<PaymentRequest> findById(Long id);

    @EntityGraph(attributePaths = "friend")
    List<PaymentRequest> findByStatusOrderByCreatedAtDesc(PaymentRequestStatus status);

    @EntityGraph(attributePaths = "friend")
    List<PaymentRequest> findByFriendIdAndStatusOrderByCreatedAtDesc(Long friendId, PaymentRequestStatus status);

    @EntityGraph(attributePaths = "friend")
    List<PaymentRequest> findTop10ByFriendIdOrderByCreatedAtDesc(Long friendId);

    void deleteByFriendId(Long friendId);
}

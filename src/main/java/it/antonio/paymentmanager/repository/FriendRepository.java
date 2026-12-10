package it.antonio.paymentmanager.repository;

import it.antonio.paymentmanager.entity.Friend;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Repository
public interface FriendRepository extends JpaRepository<Friend, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from Friend f where f.id = :id")
    Optional<Friend> findByIdForUpdate(@Param("id") Long id);

    Optional<Friend> findByTelegramUserId(Long telegramUserId);
    Optional<Friend> findByAccessToken(String accessToken);
    List<Friend> findByActiveTrue();
    List<Friend> findByBalanceLessThan(BigDecimal amount);
    Optional<Friend> findByNameIgnoreCase(String name);
    List<Friend> findByAdminTrue();
    List<Friend> findAllByOrderByAdminDescNameAsc();
}

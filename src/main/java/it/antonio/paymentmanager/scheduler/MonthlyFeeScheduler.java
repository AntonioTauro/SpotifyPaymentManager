package it.antonio.paymentmanager.scheduler;

import it.antonio.paymentmanager.entity.Friend;
import it.antonio.paymentmanager.entity.Transaction;
import it.antonio.paymentmanager.entity.TransactionType;
import it.antonio.paymentmanager.repository.FriendRepository;
import it.antonio.paymentmanager.repository.TransactionRepository;
import it.antonio.paymentmanager.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class MonthlyFeeScheduler {
    private static final ZoneId ROME_ZONE = ZoneId.of("Europe/Rome");

    private final TransactionRepository transactionRepository;
    private final FriendRepository friendRepository;
    private final NotificationService notificationService;

    @Value("${app.spotify.monthly-fee}")
    private BigDecimal monthlyFee;

    public record MonthlyFeeRunResult(int chargedCount, int skippedCount, String month) {
    }

    @Scheduled(cron = "${app.spotify.cron-schedule}", zone = "Europe/Rome")
    @Transactional
    public void processMonthlyFee() {
        MonthlyFeeRunResult result = processMonthlyFeeIdempotent();
        log.info("Monthly fee scheduled ({}): addebitati={}, già coperti={}",
                result.month(), result.chargedCount(), result.skippedCount());
    }

    @Transactional
    public MonthlyFeeRunResult processMonthlyFeeIdempotent() {
        String currentMonth = YearMonth.now(ROME_ZONE).toString();
        List<Friend> activeFriends = friendRepository.findByActiveTrue();

        int charged = 0;
        int skipped = 0;

        for (Friend friend : activeFriends) {
            if (friend.isAdmin()) {
                continue;
            }
            if (currentMonth.equals(friend.getLastChargedMonth())) {
                skipped++;
                continue;
            }

            friend.setBalance(friend.getBalance().subtract(monthlyFee));
            friend.setLastChargedMonth(currentMonth);
            friendRepository.save(friend);

            Transaction transaction = Transaction.builder()
                    .friend(friend)
                    .amount(monthlyFee.negate())
                    .date(LocalDateTime.now(ROME_ZONE))
                    .type(TransactionType.MONTHLY_FEE)
                    .build();
            transactionRepository.save(transaction);

            notificationService.notifyFriend(
                    friend,
                    "Quota mensile Spotify",
                    "Addebitata la quota mensile di " + monthlyFee + "€. Saldo attuale: " + friend.getBalance() + "€."
            );
            charged++;
            log.info("Addebitata quota mensile ({}) per l'utente {}", currentMonth, friend.getName());
        }

        return new MonthlyFeeRunResult(charged, skipped, currentMonth);
    }
}

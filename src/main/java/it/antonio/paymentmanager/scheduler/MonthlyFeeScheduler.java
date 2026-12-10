package it.antonio.paymentmanager.scheduler;

import it.antonio.paymentmanager.entity.Friend;
import it.antonio.paymentmanager.entity.TransactionType;
import it.antonio.paymentmanager.service.FriendService;
import it.antonio.paymentmanager.service.NotificationService;
import it.antonio.paymentmanager.service.TransactionService;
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

    private final FriendService friendService;
    private final TransactionService transactionService;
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
        List<Friend> activeFriends = friendService.getActiveFriends();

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

            Friend updated = friendService.chargeMonthlyFee(friend, monthlyFee, currentMonth);
            transactionService.recordTransaction(
                    updated,
                    monthlyFee.negate(),
                    TransactionType.MONTHLY_FEE,
                    LocalDateTime.now(ROME_ZONE)
            );

            notificationService.notifyFriend(
                    updated,
                    "Quota mensile Spotify",
                    "Addebitata la quota mensile di " + monthlyFee + "€. Saldo attuale: " + updated.getBalance() + "€."
            );
            charged++;
            log.info("Addebitata quota mensile ({}) per l'utente {}", currentMonth, updated.getName());
        }

        return new MonthlyFeeRunResult(charged, skipped, currentMonth);
    }
}

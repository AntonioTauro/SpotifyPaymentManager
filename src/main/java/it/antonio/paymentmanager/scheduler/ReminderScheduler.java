package it.antonio.paymentmanager.scheduler;

import it.antonio.paymentmanager.entity.Friend;
import it.antonio.paymentmanager.repository.FriendRepository;
import it.antonio.paymentmanager.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

@Component
@RequiredArgsConstructor
public class ReminderScheduler {
    private static final Logger logger = LoggerFactory.getLogger(ReminderScheduler.class);
    private static final ZoneId ROME_ZONE = ZoneId.of("Europe/Rome");

    private final FriendRepository friendRepository;
    private final NotificationService notificationService;

    @Value("${app.spotify.monthly-fee}")
    private BigDecimal monthlyFee;

    @Scheduled(cron = "0 0 10 * * *", zone = "Europe/Rome")
    public void processReminders() {
        logger.info("Processing daily scanning for reminders...");
        // Include anche gli utenti active = false che devono ancora saldare un debito
        List<Friend> friendsToRemind = friendRepository.findByBalanceLessThan(BigDecimal.ZERO);
        DayOfWeek today = LocalDate.now(ROME_ZONE).getDayOfWeek();

        BigDecimal criticalThreshold = monthlyFee.multiply(BigDecimal.valueOf(-4));
        BigDecimal warningThreshold = monthlyFee.multiply(BigDecimal.valueOf(-3));

        for (Friend friend : friendsToRemind) {
            if (friend.isAdmin()) {
                continue;
            }
            BigDecimal balance = friend.getBalance();
            boolean toBeReminded = false;
            String urgencyLabel = "";

            if (balance.compareTo(criticalThreshold) <= 0) {
                toBeReminded = true;
                urgencyLabel = "🚨 AVVISO CRITICO";
            } else if (balance.compareTo(warningThreshold) <= 0) {
                if (today == DayOfWeek.MONDAY || today == DayOfWeek.THURSDAY) {
                    toBeReminded = true;
                    urgencyLabel = "⚠️ SOLLECITO DI PAGAMENTO";
                }
            } else {
                if (today == DayOfWeek.MONDAY) {
                    toBeReminded = true;
                    urgencyLabel = "🔔 Promemoria Settimanale";
                }
            }

            if (toBeReminded) {
                String msg = urgencyLabel + "\n\n" +
                        "Ciao " + friend.getName() + ",\n" +
                        "Il tuo saldo è in rosso di " + balance.abs() + "€.\n" +
                        "Apri l'app SpotiPay (o digita /saldo su Telegram) per vedere le istruzioni e rimetterti in pari!\n" +
                        "Grazie!\nSpotiPay (schiavo di Antonio)";
                notificationService.notifyFriend(friend, urgencyLabel, msg);
                logger.info("Inviato reminder ({}) a: {}", urgencyLabel, friend.getName());
            }
        }
        logger.info("Daily scanning for reminders done. Debtors found: {}", friendsToRemind.size());
    }
}

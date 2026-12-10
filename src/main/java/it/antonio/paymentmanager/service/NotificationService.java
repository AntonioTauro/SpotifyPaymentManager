package it.antonio.paymentmanager.service;

import it.antonio.paymentmanager.entity.Friend;
import it.antonio.paymentmanager.repository.FriendRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationService {

    private final WebPushService webPushService;
    private final FriendRepository friendRepository;
    private final ObjectProvider<TelegramNotifier> telegramNotifierProvider;

    public void notifyFriend(Friend friend, String title, String message) {
        if (friend == null) {
            return;
        }
        // 1. Web Push (iOS PWA / Android / Desktop)
        webPushService.sendToFriend(friend, title, message, "/");

        // 2. Telegram (solo se l'utente ha un ID Telegram valido)
        if (friend.hasTelegram()) {
            TelegramNotifier telegram = telegramNotifierProvider.getIfAvailable();
            if (telegram != null) {
                telegram.sendMessage(friend.getTelegramUserId(), message);
            }
        }
    }

    public void notifyAdminsNewPaymentRequest(Long requestId, Friend friend, BigDecimal amount) {
        List<Friend> admins = friendRepository.findByAdminTrue();
        String title = "Richiesta pagamento da " + friend.getName();
        String body = friend.getName() + " ha dichiarato un pagamento di " + amount + "€. Apri l'app per confermare.";

        TelegramNotifier telegram = telegramNotifierProvider.getIfAvailable();

        for (Friend admin : admins) {
            webPushService.sendToFriend(admin, title, body, "/");
            if (admin.hasTelegram() && telegram != null) {
                telegram.sendPaymentRequestApproval(
                        admin.getTelegramUserId(),
                        requestId,
                        friend.getName(),
                        friend.getTelegramUserId(),
                        amount
                );
            }
        }
    }
}

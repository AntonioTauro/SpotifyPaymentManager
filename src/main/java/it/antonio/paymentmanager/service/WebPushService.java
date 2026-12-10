package it.antonio.paymentmanager.service;

import it.antonio.paymentmanager.entity.Friend;
import it.antonio.paymentmanager.entity.PushSubscription;
import it.antonio.paymentmanager.repository.PushSubscriptionRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import nl.martijndwars.webpush.Notification;
import nl.martijndwars.webpush.PushService;
import org.apache.http.HttpResponse;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.Security;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class WebPushService {

    private final PushSubscriptionRepository pushSubscriptionRepository;

    @Value("${app.webpush.public-key:}")
    private String publicKey;

    @Value("${app.webpush.private-key:}")
    private String privateKey;

    @Value("${app.webpush.subject:mailto:admin@spotipay.local}")
    private String subject;

    private PushService pushService;

    @PostConstruct
    public void init() {
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(new BouncyCastleProvider());
        }
        if (publicKey != null && !publicKey.isBlank() && privateKey != null && !privateKey.isBlank()) {
            try {
                this.pushService = new PushService(publicKey.trim(), privateKey.trim(), subject.trim());
                log.info("WebPushService inizializzato correttamente con chiavi VAPID.");
            } catch (Exception e) {
                log.error("Errore durante l'inizializzazione delle chiavi VAPID. Le notifiche Web Push saranno disabilitate.", e);
            }
        } else {
            log.warn("Chiavi VAPID non configurate (VAPID_PUBLIC_KEY / VAPID_PRIVATE_KEY). Notifiche Web Push disabilitate.");
        }
    }

    public boolean isConfigured() {
        return pushService != null;
    }

    public String getPublicKey() {
        return publicKey != null ? publicKey.trim() : "";
    }

    @Transactional
    public void subscribe(Friend friend, String endpoint, String p256dh, String auth) {
        if (endpoint == null || endpoint.isBlank() || p256dh == null || p256dh.isBlank() || auth == null || auth.isBlank()) {
            throw new IllegalArgumentException("Dati di sottoscrizione push incompleti");
        }
        PushSubscription sub = pushSubscriptionRepository.findByEndpoint(endpoint)
                .map(existing -> {
                    existing.setFriend(friend);
                    existing.setP256dh(p256dh);
                    existing.setAuth(auth);
                    return existing;
                })
                .orElseGet(() -> PushSubscription.builder()
                        .friend(friend)
                        .endpoint(endpoint)
                        .p256dh(p256dh)
                        .auth(auth)
                        .createdAt(LocalDateTime.now())
                        .build());
        pushSubscriptionRepository.save(sub);
        log.info("Sottoscrizione Web Push salvata per {}", friend.getName());
    }

    @Transactional
    public void unsubscribe(String endpoint) {
        if (endpoint != null && !endpoint.isBlank()) {
            pushSubscriptionRepository.deleteByEndpoint(endpoint);
        }
    }

    @Transactional
    public void deleteByFriendId(Long friendId) {
        pushSubscriptionRepository.deleteByFriendId(friendId);
    }

    @Transactional(readOnly = true)
    public boolean hasSubscription(Long friendId) {
        return pushSubscriptionRepository.existsByFriendId(friendId);
    }

    public void sendToFriend(Friend friend, String title, String body, String url) {
        if (pushService == null) {
            return;
        }
        List<PushSubscription> subscriptions = pushSubscriptionRepository.findByFriendId(friend.getId());
        if (subscriptions.isEmpty()) {
            return;
        }

        String payload = buildJsonPayload(title, body, url != null ? url : "/");
        for (PushSubscription sub : subscriptions) {
            try {
                Notification notification = new Notification(sub.getEndpoint(), sub.getP256dh(), sub.getAuth(), payload);
                HttpResponse response = pushService.send(notification);
                int status = response.getStatusLine().getStatusCode();
                if (status == 404 || status == 410) {
                    log.info("Rimozione subscription push scaduta (HTTP {}) per {}", status, friend.getName());
                    pushSubscriptionRepository.delete(sub);
                } else if (status >= 400) {
                    log.warn("Invio Web Push fallito con HTTP {} per {}", status, friend.getName());
                }
            } catch (Exception e) {
                log.error("Errore durante l'invio della notifica Web Push a {}", friend.getName(), e);
            }
        }
    }

    private String buildJsonPayload(String title, String body, String url) {
        return "{\"title\":\"" + escapeJson(title) +
                "\",\"body\":\"" + escapeJson(body) +
                "\",\"url\":\"" + escapeJson(url) + "\"}";
    }

    private String escapeJson(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "");
    }
}

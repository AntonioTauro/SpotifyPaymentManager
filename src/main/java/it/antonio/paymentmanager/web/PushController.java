package it.antonio.paymentmanager.web;

import it.antonio.paymentmanager.entity.Friend;
import it.antonio.paymentmanager.service.WebPushService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/push")
@RequiredArgsConstructor
public class PushController {

    private final TokenAuthHelper authHelper;
    private final WebPushService webPushService;

    @GetMapping("/vapid-public-key")
    public Map<String, Object> getVapidPublicKey(HttpServletRequest request) {
        authHelper.requireAuthenticated(request);
        return Map.of(
                "configured", webPushService.isConfigured(),
                "publicKey", webPushService.getPublicKey()
        );
    }

    @PostMapping("/subscribe")
    public Map<String, String> subscribe(
            HttpServletRequest request,
            @RequestBody ApiDtos.PushSubscriptionBody body) {
        Friend friend = authHelper.requireAuthenticated(request);
        if (body == null) {
            throw new IllegalArgumentException("Payload sottoscrizione mancante");
        }
        webPushService.subscribe(friend, body.endpoint(), body.p256dh(), body.auth());
        return Map.of("status", "subscribed");
    }

    @PostMapping("/unsubscribe")
    public Map<String, String> unsubscribe(
            HttpServletRequest request,
            @RequestBody ApiDtos.UnsubscribeBody body) {
        authHelper.requireAuthenticated(request);
        if (body != null && body.endpoint() != null) {
            webPushService.unsubscribe(body.endpoint());
        }
        return Map.of("status", "unsubscribed");
    }
}

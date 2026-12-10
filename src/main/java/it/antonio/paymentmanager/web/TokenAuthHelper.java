package it.antonio.paymentmanager.web;

import it.antonio.paymentmanager.entity.Friend;
import it.antonio.paymentmanager.service.FriendService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class TokenAuthHelper {

    public static final String HEADER_ACCESS_TOKEN = "X-Access-Token";
    private final FriendService friendService;

    public Friend requireAuthenticated(HttpServletRequest request) {
        String token = extractToken(request);
        if (token == null || token.isBlank()) {
            throw new UnauthorizedException("Token di accesso mancante. Apri il tuo link personale o inserisci il codice.");
        }
        return friendService.findByAccessToken(token)
                .orElseThrow(() -> new UnauthorizedException("Token di accesso non valido o scaduto."));
    }

    public Friend requireAdmin(HttpServletRequest request) {
        Friend friend = requireAuthenticated(request);
        if (!friend.isAdmin()) {
            throw new ForbiddenException("Accesso negato: area riservata all'amministratore.");
        }
        return friend;
    }

    private String extractToken(HttpServletRequest request) {
        String direct = request.getHeader(HEADER_ACCESS_TOKEN);
        if (direct != null && !direct.isBlank()) {
            return direct.trim();
        }
        String auth = request.getHeader("Authorization");
        if (auth != null && auth.startsWith("Bearer ")) {
            return auth.substring(7).trim();
        }
        return null;
    }

    public static class UnauthorizedException extends RuntimeException {
        public UnauthorizedException(String message) {
            super(message);
        }
    }

    public static class ForbiddenException extends RuntimeException {
        public ForbiddenException(String message) {
            super(message);
        }
    }
}

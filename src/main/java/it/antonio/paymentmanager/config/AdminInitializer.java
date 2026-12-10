package it.antonio.paymentmanager.config;

import it.antonio.paymentmanager.entity.Friend;
import it.antonio.paymentmanager.repository.FriendRepository;
import it.antonio.paymentmanager.service.PasswordHasher;
import it.antonio.paymentmanager.service.TokenGenerator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
@Slf4j
public class AdminInitializer implements CommandLineRunner {
    private final FriendRepository friendRepository;

    @Value("${telegram.bot.admin-id:0}")
    private Long adminId;

    @Value("${app.admin.name:Antonio}")
    private String adminName;

    @Value("${app.admin.password:admin123}")
    private String adminPassword;

    @Override
    public void run(String... args) {
        Friend admin = resolveOrCreateAdmin();
        log.info("Admin pronto per il login Web App — Nome: '{}' (imposta APP_ADMIN_PASSWORD in produzione)", admin.getName());
    }

    private Friend resolveOrCreateAdmin() {
        List<Friend> admins = friendRepository.findByAdminTrue();
        if (!admins.isEmpty()) {
            Friend existing = admins.get(0);
            boolean changed = false;
            if (existing.getPasswordHash() == null || existing.getPasswordHash().isBlank()) {
                existing.setPasswordHash(PasswordHasher.hash(adminPassword));
                changed = true;
            }
            if ("Antonio (Admin)".equals(existing.getName())) {
                existing.setName(adminName);
                changed = true;
            }
            return changed ? friendRepository.save(existing) : existing;
        }

        if (adminId != null && adminId > 0) {
            Optional<Friend> existingByTelegram = friendRepository.findByTelegramUserId(adminId);
            if (existingByTelegram.isPresent()) {
                Friend existing = existingByTelegram.get();
                existing.setAdmin(true);
                if (existing.getAccessToken() == null || existing.getAccessToken().isBlank()) {
                    existing.setAccessToken(TokenGenerator.generateAccessToken());
                }
                if (existing.getPasswordHash() == null || existing.getPasswordHash().isBlank()) {
                    existing.setPasswordHash(PasswordHasher.hash(adminPassword));
                }
                return friendRepository.save(existing);
            }
        }

        log.info("Admin non trovato nel database. Creazione utente Admin automatico...");
        Friend admin = Friend.builder()
                .name(adminName)
                .telegramUserId(adminId != null && adminId > 0 ? adminId : null)
                .accessToken(TokenGenerator.generateAccessToken())
                .passwordHash(PasswordHasher.hash(adminPassword))
                .balance(BigDecimal.ZERO)
                .active(true)
                .admin(true)
                .build();

        return friendRepository.save(admin);
    }
}

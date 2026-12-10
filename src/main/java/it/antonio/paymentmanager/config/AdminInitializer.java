package it.antonio.paymentmanager.config;

import it.antonio.paymentmanager.entity.Friend;
import it.antonio.paymentmanager.service.FriendService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class AdminInitializer implements CommandLineRunner {
    private final FriendService friendService;

    @Value("${telegram.bot.admin-id:0}")
    private Long adminId;

    @Value("${app.admin.name:Antonio}")
    private String adminName;

    @Value("${app.admin.password:admin123}")
    private String adminPassword;

    @Override
    public void run(String... args) {
        Friend admin = friendService.resolveOrCreateAdmin(adminName, adminPassword, adminId);
        log.info("Admin pronto per il login Web App — Nome: '{}' (imposta APP_ADMIN_PASSWORD in produzione)", admin.getName());
    }
}

package it.antonio.paymentmanager.service;

import it.antonio.paymentmanager.entity.Friend;
import it.antonio.paymentmanager.entity.Transaction;
import it.antonio.paymentmanager.entity.TransactionType;
import it.antonio.paymentmanager.repository.FriendRepository;
import it.antonio.paymentmanager.repository.PaymentRequestRepository;
import it.antonio.paymentmanager.repository.PushSubscriptionRepository;
import it.antonio.paymentmanager.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class FriendService {

    private static final ZoneId ROME_ZONE = ZoneId.of("Europe/Rome");
    private static final int BILLING_DAY = 6;

    private final FriendRepository friendRepository;
    private final TransactionRepository transactionRepository;
    private final PaymentRequestRepository paymentRequestRepository;
    private final PushSubscriptionRepository pushSubscriptionRepository;

    @Transactional(readOnly = true)
    public List<Friend> getAllFriends() {
        return friendRepository.findAllByOrderByAdminDescNameAsc();
    }

    @Transactional(readOnly = true)
    public List<Friend> getActiveFriends() {
        return friendRepository.findByActiveTrue();
    }

    @Transactional(readOnly = true)
    public Optional<Friend> findByAccessToken(String accessToken) {
        if (accessToken == null || accessToken.isBlank()) {
            return Optional.empty();
        }
        return friendRepository.findByAccessToken(accessToken.trim());
    }

    @Transactional(readOnly = true)
    public Optional<Friend> findByTelegramUserId(Long telegramUserId) {
        if (telegramUserId == null) {
            return Optional.empty();
        }
        return friendRepository.findByTelegramUserId(telegramUserId);
    }

    @Transactional(readOnly = true)
    public Friend getById(Long id) {
        return friendRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Utente non trovato nel database"));
    }

    @Transactional(readOnly = true)
    public Friend authenticate(String name, String rawPassword) {
        if (name == null || name.isBlank() || rawPassword == null || rawPassword.isBlank()) {
            throw new IllegalArgumentException("Inserisci nome e password/PIN");
        }
        Friend friend = friendRepository.findByNameIgnoreCase(name.trim())
                .orElseThrow(() -> new IllegalArgumentException("Nome o password non corretti"));

        if (!PasswordHasher.matches(rawPassword, friend.getPasswordHash())) {
            throw new IllegalArgumentException("Nome o password non corretti");
        }
        return friend;
    }

    @Transactional
    public Friend createFriend(String name, Long telegramUserId, BigDecimal initialBalance) {
        return createFriend(name, telegramUserId, initialBalance, "1234");
    }

    @Transactional
    public Friend createFriend(String name, Long telegramUserId, BigDecimal initialBalance, String rawPassword) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Il nome non può essere vuoto");
        }
        String cleanName = name.trim();
        if (friendRepository.findByNameIgnoreCase(cleanName).isPresent()) {
            throw new IllegalArgumentException("Esiste già un membro chiamato " + cleanName);
        }

        Long normalizedTelegramId = (telegramUserId != null && telegramUserId > 0) ? telegramUserId : null;
        if (normalizedTelegramId != null && friendRepository.findByTelegramUserId(normalizedTelegramId).isPresent()) {
            throw new IllegalArgumentException("Esiste già un utente con ID Telegram " + normalizedTelegramId);
        }

        String effectivePassword = (rawPassword != null && !rawPassword.isBlank()) ? rawPassword.trim() : "1234";
        BigDecimal balance = initialBalance != null ? initialBalance : BigDecimal.ZERO;

        // Se il membro viene inserito dal giorno 6 in poi, consideriamo il mese corrente già coperto
        LocalDate today = LocalDate.now(ROME_ZONE);
        String initialChargedMonth = today.getDayOfMonth() >= BILLING_DAY
                ? YearMonth.from(today).toString()
                : null;

        Friend friend = Friend.builder()
                .name(cleanName)
                .telegramUserId(normalizedTelegramId)
                .accessToken(TokenGenerator.generateAccessToken())
                .passwordHash(PasswordHasher.hash(effectivePassword))
                .balance(balance)
                .active(true)
                .admin(false)
                .lastChargedMonth(initialChargedMonth)
                .build();

        Friend saved = friendRepository.save(friend);

        if (balance.compareTo(BigDecimal.ZERO) != 0) {
            Transaction tx = Transaction.builder()
                    .friend(saved)
                    .amount(balance)
                    .date(LocalDateTime.now())
                    .type(TransactionType.ADJUSTMENT)
                    .build();
            transactionRepository.save(tx);
        }

        return saved;
    }

    @Transactional
    public Friend updateFriend(Long friendId, String name, Long telegramUserId) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Il nome non può essere vuoto");
        }
        Friend friend = getById(friendId);
        String cleanName = name.trim();

        friendRepository.findByNameIgnoreCase(cleanName)
                .filter(other -> !other.getId().equals(friendId))
                .ifPresent(other -> {
                    throw new IllegalArgumentException("Esiste già un membro chiamato " + cleanName);
                });

        Long normalizedTelegramId = (telegramUserId != null && telegramUserId > 0) ? telegramUserId : null;
        if (normalizedTelegramId != null) {
            friendRepository.findByTelegramUserId(normalizedTelegramId)
                    .filter(other -> !other.getId().equals(friendId))
                    .ifPresent(other -> {
                        throw new IllegalArgumentException("ID Telegram già associato a " + other.getName());
                    });
        }

        friend.setName(cleanName);
        friend.setTelegramUserId(normalizedTelegramId);
        return friendRepository.save(friend);
    }

    @Transactional
    public void deleteFriend(Long friendId) {
        Friend friend = getById(friendId);
        if (friend.isAdmin()) {
            throw new IllegalArgumentException("Non puoi eliminare l'account amministratore");
        }
        pushSubscriptionRepository.deleteByFriendId(friendId);
        paymentRequestRepository.deleteByFriendId(friendId);
        transactionRepository.deleteByFriendId(friendId);
        friendRepository.delete(friend);
    }

    @Transactional
    public Friend updatePassword(Long friendId, String newRawPassword) {
        if (newRawPassword == null || newRawPassword.trim().length() < 4) {
            throw new IllegalArgumentException("La password/PIN deve avere almeno 4 caratteri");
        }
        Friend friend = getById(friendId);
        friend.setPasswordHash(PasswordHasher.hash(newRawPassword.trim()));
        friend.setAccessToken(TokenGenerator.generateAccessToken());
        return friendRepository.save(friend);
    }

    @Transactional
    public Friend changeOwnPassword(Long friendId, String currentPassword, String newPassword) {
        Friend friend = getById(friendId);
        if (!PasswordHasher.matches(currentPassword, friend.getPasswordHash())) {
            throw new IllegalArgumentException("Il PIN/password attuale non è corretto");
        }
        return updatePassword(friendId, newPassword);
    }

    @Transactional
    public Friend setBalance(Long friendId, BigDecimal newBalance) {
        if (newBalance == null) {
            throw new IllegalArgumentException("Il saldo non può essere nullo");
        }
        Friend friend = getById(friendId);
        BigDecimal delta = newBalance.subtract(friend.getBalance());
        friend.setBalance(newBalance);
        Friend saved = friendRepository.save(friend);

        if (delta.compareTo(BigDecimal.ZERO) != 0) {
            Transaction tx = Transaction.builder()
                    .friend(saved)
                    .amount(delta)
                    .date(LocalDateTime.now())
                    .type(TransactionType.ADJUSTMENT)
                    .build();
            transactionRepository.save(tx);
        }

        return saved;
    }

    @Transactional
    public Friend setActive(Long friendId, boolean active) {
        Friend friend = getById(friendId);
        friend.setActive(active);
        return friendRepository.save(friend);
    }

    @Transactional(readOnly = true)
    public List<Transaction> getRecentTransactions(Long friendId, int limit) {
        if (limit <= 5) {
            return transactionRepository.findTop5ByFriendIdOrderByDateDesc(friendId);
        }
        return transactionRepository.findTop20ByFriendIdOrderByDateDesc(friendId);
    }
}

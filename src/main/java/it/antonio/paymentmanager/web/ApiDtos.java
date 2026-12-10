package it.antonio.paymentmanager.web;

import it.antonio.paymentmanager.entity.Friend;
import it.antonio.paymentmanager.entity.PaymentRequest;
import it.antonio.paymentmanager.entity.Transaction;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class ApiDtos {

    private ApiDtos() {
    }

    public record LoginBody(String name, String password) {
    }

    public record LoginResponse(String token, Long id, String name, boolean admin) {
    }

    public record TransactionDto(
            Long id,
            BigDecimal amount,
            String type,
            LocalDateTime date
    ) {
        public static TransactionDto from(Transaction t) {
            return new TransactionDto(t.getId(), t.getAmount(), t.getType().name(), t.getDate());
        }
    }

    public record PaymentRequestDto(
            Long id,
            Long friendId,
            String friendName,
            BigDecimal amount,
            String status,
            LocalDateTime createdAt
    ) {
        public static PaymentRequestDto from(PaymentRequest pr) {
            return new PaymentRequestDto(
                    pr.getId(),
                    pr.getFriend().getId(),
                    pr.getFriend().getName(),
                    pr.getAmount(),
                    pr.getStatus().name(),
                    pr.getCreatedAt()
            );
        }
    }

    public record MeResponse(
            Long id,
            String name,
            BigDecimal balance,
            boolean active,
            boolean admin,
            String paymentInfo,
            BigDecimal monthlyFee,
            boolean pushConfigured,
            boolean pushSubscribed,
            List<TransactionDto> recentTransactions,
            List<PaymentRequestDto> pendingRequests
    ) {
    }

    public record FriendSummaryDto(
            Long id,
            String name,
            Long telegramUserId,
            BigDecimal balance,
            boolean active,
            boolean admin,
            boolean hasTelegram,
            boolean pushSubscribed
    ) {
        public static FriendSummaryDto from(Friend f, boolean pushSubscribed) {
            return new FriendSummaryDto(
                    f.getId(),
                    f.getName(),
                    f.getTelegramUserId(),
                    f.getBalance(),
                    f.isActive(),
                    f.isAdmin(),
                    f.hasTelegram(),
                    pushSubscribed
            );
        }
    }

    public record AdminOverviewResponse(
            BigDecimal totalDebtToRecover,
            long activeMembersCount,
            List<FriendSummaryDto> friends,
            List<PaymentRequestDto> pendingRequests
    ) {
    }

    public record AmountBody(BigDecimal amount) {
    }

    public record CreateFriendBody(String name, Long telegramUserId, BigDecimal initialBalance, String password) {
    }

    public record UpdateFriendBody(String name, Long telegramUserId) {
    }

    public record UpdateBalanceBody(BigDecimal balance) {
    }

    public record UpdateActiveBody(boolean active) {
    }

    public record UpdatePasswordBody(String password) {
    }

    public record ChangeOwnPasswordBody(String currentPassword, String newPassword) {
    }

    public record PushSubscriptionBody(String endpoint, String p256dh, String auth) {
    }

    public record UnsubscribeBody(String endpoint) {
    }
}

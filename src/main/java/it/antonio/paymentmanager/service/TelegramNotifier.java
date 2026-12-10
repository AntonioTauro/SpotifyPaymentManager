package it.antonio.paymentmanager.service;

import java.math.BigDecimal;

public interface TelegramNotifier {
    void sendMessage(Long chatId, String text);
    void sendPaymentRequestApproval(Long adminChatId, Long requestId, String friendName, Long friendTelegramId, BigDecimal amount);
}

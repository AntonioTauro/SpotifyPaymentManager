package it.antonio.paymentmanager.telegram;

import it.antonio.paymentmanager.entity.Friend;
import it.antonio.paymentmanager.entity.PaymentRequest;
import it.antonio.paymentmanager.entity.Transaction;
import it.antonio.paymentmanager.service.FriendService;
import it.antonio.paymentmanager.service.NotificationService;
import it.antonio.paymentmanager.service.PaymentRequestService;
import it.antonio.paymentmanager.service.PaymentService;
import it.antonio.paymentmanager.service.TelegramNotifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.bots.TelegramLongPollingBot;
import org.telegram.telegrambots.meta.api.methods.AnswerCallbackQuery;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.EditMessageText;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Component
@ConditionalOnProperty(name = "telegram.bot.enabled", havingValue = "true", matchIfMissing = true)
public class SpotifyBot extends TelegramLongPollingBot implements TelegramNotifier {

    private static final Logger logger = LoggerFactory.getLogger(SpotifyBot.class);
    private final String botUsername;
    private final Long adminId;
    private final String paymentInfo;
    private final FriendService friendService;
    private final PaymentService paymentService;
    private final PaymentRequestService paymentRequestService;
    private final NotificationService notificationService;

    public SpotifyBot(
            @Value("${telegram.bot.token}") String botToken,
            @Value("${telegram.bot.username}") String botUsername,
            @Value("${telegram.bot.admin-id:0}") Long adminId,
            @Value("${app.payment.info}") String paymentInfo,
            FriendService friendService,
            PaymentService paymentService,
            PaymentRequestService paymentRequestService,
            NotificationService notificationService) {
        super(botToken);
        this.botUsername = botUsername;
        this.adminId = adminId;
        this.paymentInfo = paymentInfo;
        this.friendService = friendService;
        this.paymentService = paymentService;
        this.paymentRequestService = paymentRequestService;
        this.notificationService = notificationService;
    }

    @Override
    public String getBotUsername() {
        return botUsername;
    }

    @Override
    public void onUpdateReceived(Update update) {
        if (update.hasCallbackQuery()) {
            handleCallbackQuery(update);
            return;
        }

        if (!update.hasMessage() || !update.getMessage().hasText()) {
            return;
        }

        String messageText = update.getMessage().getText().trim();
        Long chatId = update.getMessage().getChatId();
        String userName = update.getMessage().getFrom().getFirstName();
        String command = messageText.split("\\s+")[0];

        logger.info("Comando ricevuto da {}: {}", userName, messageText);

        boolean isAdmin = chatId.equals(adminId);

        try {
            switch (command) {
                case "/start" -> handleStart(chatId, userName);
                case "/saldo" -> handleSaldo(chatId);
                case "/paga" -> handlePagamento(chatId, messageText);
                case "/versa" -> {
                    if (isAdmin) handleVersa(chatId, messageText);
                    else sendMessage(chatId, "⛔ Accesso Negato: solo l'amministratore può registrare pagamenti.");
                }
                case "/aggiungi" -> {
                    if (isAdmin) handleAggiungi(chatId, messageText);
                    else sendMessage(chatId, "⛔ Accesso Negato: solo l'amministratore può aggiungere utenti.");
                }
                case "/set" -> {
                    if (isAdmin) handleSet(chatId, messageText);
                    else sendMessage(chatId, "⛔ Accesso Negato: solo l'amministratore può usare questo comando.");
                }
                case "/disattiva" -> {
                    if (isAdmin) handleDisattiva(chatId, messageText);
                    else sendMessage(chatId, "⛔ Accesso Negato: solo l'amministratore può usare questo comando.");
                }
                case "/attiva" -> {
                    if (isAdmin) handleAttiva(chatId, messageText);
                    else sendMessage(chatId, "⛔ Accesso Negato: solo l'amministratore può usare questo comando.");
                }
                default -> {
                    if (isAdmin) {
                        sendMessage(chatId, "❓ Comando non riconosciuto. Usa /saldo, /versa, /aggiungi, /set, /disattiva, /attiva.");
                    } else {
                        sendMessage(chatId, "❓ Comando non riconosciuto. Puoi usare i comandi /saldo o /paga.");
                    }
                }
            }
        } catch (Exception e) {
            logger.error("Errore durante l'elaborazione del comando", e);
            sendMessage(chatId, "❌ Errore: " + e.getMessage());
        }
    }

    private void handleSaldo(Long chatId) {
        if (chatId.equals(adminId)) {
            List<Friend> allFriends = friendService.getActiveFriends();
            if (allFriends.isEmpty()) {
                sendMessage(chatId, "📭 Il database è vuoto. Non ci sono amici registrati.");
                return;
            }

            StringBuilder adminResponse = new StringBuilder();
            adminResponse.append("👑 *SITUAZIONE GLOBALE GRUPPO SPOTIFY* 👑\n\n");

            BigDecimal totaleDebiti = BigDecimal.ZERO;

            for (Friend f : allFriends) {
                String icona = f.getBalance().compareTo(BigDecimal.ZERO) < 0 ? "🔴" : "🟢";
                String tgLabel = f.hasTelegram() ? String.valueOf(f.getTelegramUserId()) : "solo WebApp";
                adminResponse.append(icona).append(" ")
                        .append(f.getName()).append(" (").append(tgLabel).append("): ")
                        .append(f.getBalance()).append("€\n");

                if (f.getBalance().compareTo(BigDecimal.ZERO) < 0) {
                    totaleDebiti = totaleDebiti.add(f.getBalance());
                }
            }

            adminResponse.append("\n💸 *Crediti totali da recuperare:* ").append(totaleDebiti.abs()).append("€");
            sendMessage(chatId, adminResponse.toString());
            return;
        }

        Friend friend = friendService.findByTelegramUserId(chatId)
                .orElseThrow(() -> new RuntimeException("Non sei registrato. Chiedi ad Antonio di aggiungerti."));

        StringBuilder response = new StringBuilder();
        response.append("👤 *Il tuo Saldo Attuale:* ").append(friend.getBalance()).append("€\n\n");

        if (friend.getBalance().compareTo(BigDecimal.ZERO) < 0) {
            response.append("⚠️ *ATTENZIONE:* Sei in debito!\n")
                    .append("Per rimetterti in pari, segui queste istruzioni:\n")
                    .append("👉 ").append(paymentInfo).append("\n\n");
        }

        response.append("📄 *Ultimi 5 movimenti:*\n");

        List<Transaction> ultimiMovimenti = friendService.getRecentTransactions(friend.getId(), 5);
        for (Transaction t : ultimiMovimenti) {
            String icona = t.getAmount().compareTo(BigDecimal.ZERO) < 0 ? "🔴" : "🟢";
            response.append(icona).append(" ").append(t.getAmount()).append("€\n");
        }

        sendMessage(chatId, response.toString());
    }

    private void handleStart(Long chatId, String userName) {
        Optional<Friend> friendOpt = friendService.findByTelegramUserId(chatId);

        if (friendOpt.isEmpty()) {
            logger.warn("Tentativo di accesso non autorizzato da: {} (ID: {})", userName, chatId);
            String msg = "⛔ Accesso negato.\nNon sei registrato nel sistema.\n\n" +
                    "Se fai parte del gruppo Spotify, copia questo numero e invialo ad Antonio in chat privata per farti aggiungere:\n\n" +
                    "👉 `" + chatId + "`";
            sendMessage(chatId, msg);
        } else if (chatId.equals(adminId)) {
            sendMessage(chatId, "👑 Bentornato " + friendOpt.get().getName() + ". Puoi usare /saldo, /versa, /aggiungi, /set, /attiva, /disattiva oppure la Web App.");
        } else {
            sendMessage(chatId, "👋 Bentornato " + userName + "! Sei già registrato nel sistema. Digita /saldo per vedere la tua situazione.");
        }
    }

    @Override
    public void sendMessage(Long chatId, String text) {
        SendMessage message = new SendMessage();
        message.setChatId(String.valueOf(chatId));
        message.setText(text);
        message.setParseMode("Markdown");

        try {
            execute(message);
        } catch (TelegramApiException e) {
            if (e.getMessage() != null && e.getMessage().contains("can't parse entities")) {
                logger.warn("Parsing Markdown fallito per chat {}. Tento l'invio come testo semplice.", chatId);
                try {
                    message.setParseMode(null);
                    execute(message);
                    return;
                } catch (TelegramApiException ex) {
                    logger.error("Errore anche durante l'invio in testo semplice", ex);
                }
            }
            logger.error("Errore nell'invio del messaggio", e);
        }
    }

    @Override
    public void sendPaymentRequestApproval(Long adminChatId, Long requestId, String friendName, Long friendTelegramId, BigDecimal amount) {
        InlineKeyboardMarkup markup = new InlineKeyboardMarkup();

        InlineKeyboardButton btnApprove = new InlineKeyboardButton();
        btnApprove.setText("✅ Conferma " + amount + "€");
        btnApprove.setCallbackData("APPROVE:" + requestId);

        InlineKeyboardButton btnReject = new InlineKeyboardButton();
        btnReject.setText("❌ Rifiuta");
        btnReject.setCallbackData("REJECT:" + requestId);

        markup.setKeyboard(List.of(List.of(btnApprove, btnReject)));

        String idInfo = (friendTelegramId != null && friendTelegramId > 0) ? " (ID: `" + friendTelegramId + "`)" : " (Web App)";
        SendMessage msg = new SendMessage();
        msg.setChatId(String.valueOf(adminChatId));
        msg.setText("📩 *Richiesta di accredito #" + requestId + "*\n👤 " + friendName + idInfo + "\n💰 Importo: " + amount + "€\n\nConferma utilizzando i bottoni qui sotto (o dalla Web App):");
        msg.setParseMode("Markdown");
        msg.setReplyMarkup(markup);

        try {
            execute(msg);
        } catch (TelegramApiException e) {
            logger.error("Errore nell'invio della richiesta di approvazione su Telegram per {}", friendName, e);
        }
    }

    private void handleVersa(Long chatId, String messageText) {
        String[] parts = messageText.split("\\s+");
        if (parts.length != 3) {
            sendMessage(chatId, "⚠️ Formato errato. Usa: /versa <ID_Telegram_Amico> <Importo>");
            return;
        }

        Long targetUserId;
        BigDecimal amount;
        try {
            targetUserId = Long.parseLong(parts[1]);
            amount = new BigDecimal(parts[2].replace(",", "."));
        } catch (NumberFormatException e) {
            sendMessage(chatId, "⚠️ ID o Importo non validi.");
            return;
        }

        Friend friend = paymentService.registerPayment(targetUserId, amount);
        sendMessage(chatId, "✅ Pagamento di " + amount + "€ registrato con successo per " + friend.getName() + "!");
        notificationService.notifyFriend(friend, "Pagamento registrato",
                "💰 Antonio ha appena confermato un tuo pagamento di " + amount + "€. Nuovo saldo: " + friend.getBalance() + "€.");
    }

    private void handleAggiungi(Long chatId, String messageText) {
        String[] parts = messageText.split("\\s+");
        if (parts.length < 3 || parts.length > 4) {
            sendMessage(chatId, "⚠️ Formato errato. Usa: /aggiungi <Nome> <ID_Telegram> [Saldo_Iniziale]");
            return;
        }

        String nome = parts[1];
        Long targetUserId;
        BigDecimal amount = BigDecimal.ZERO;
        try {
            targetUserId = Long.parseLong(parts[2]);
            if (parts.length == 4) {
                amount = new BigDecimal(parts[3].replace(",", "."));
            }
        } catch (NumberFormatException e) {
            sendMessage(chatId, "⚠️ ID Telegram o saldo iniziale non validi.");
            return;
        }

        Friend newFriend = friendService.createFriend(nome, targetUserId, amount);
        sendMessage(chatId, "✅ Utente " + newFriend.getName() + " aggiunto con successo al database!");
        notificationService.notifyFriend(newFriend, "Benvenuto su SpotiPay",
                "🎉 Ciao " + newFriend.getName() + ", Antonio ti ha appena aggiunto al gestore quote Spotify! Digita /saldo per iniziare.");
    }

    private void handleSet(Long chatId, String messageText) {
        String[] parts = messageText.split("\\s+");
        if (parts.length != 3) {
            sendMessage(chatId, "⚠️ Formato errato. Usa: /set <ID_Telegram_Amico> <Saldo>");
            return;
        }

        Long targetUserId;
        BigDecimal amount;
        try {
            targetUserId = Long.parseLong(parts[1]);
            amount = new BigDecimal(parts[2].replace(",", "."));
        } catch (NumberFormatException e) {
            sendMessage(chatId, "⚠️ ID Telegram o saldo non validi.");
            return;
        }

        Friend friend = friendService.findByTelegramUserId(targetUserId)
                .orElseThrow(() -> new IllegalArgumentException("Utente con ID " + targetUserId + " non trovato."));
        Friend updated = friendService.setBalance(friend.getId(), amount);
        sendMessage(chatId, "✅ Saldo aggiornato per l'utente " + updated.getName() + " a " + amount + "€.");
        notificationService.notifyFriend(updated, "Saldo aggiornato",
                "✅ Il tuo saldo è stato aggiornato da Antonio a " + amount + "€.");
    }

    private void handleDisattiva(Long chatId, String messageText) {
        String[] parts = messageText.split("\\s+");
        if (parts.length != 2) {
            sendMessage(chatId, "⚠️ Formato errato. Usa: /disattiva <ID_Telegram_Amico>");
            return;
        }

        Long targetUserId;
        try {
            targetUserId = Long.parseLong(parts[1]);
        } catch (NumberFormatException e) {
            sendMessage(chatId, "⚠️ L'ID Telegram deve essere un numero valido.");
            return;
        }

        Friend friend = friendService.findByTelegramUserId(targetUserId)
                .orElseThrow(() -> new IllegalArgumentException("Utente con ID " + targetUserId + " non trovato."));
        friendService.setActive(friend.getId(), false);
        sendMessage(chatId, "✅ Utente " + friend.getName() + " disattivato con successo.");
    }

    private void handleAttiva(Long chatId, String messageText) {
        String[] parts = messageText.split("\\s+");
        if (parts.length != 2) {
            sendMessage(chatId, "⚠️ Formato errato. Usa: /attiva <ID_Telegram_Amico>");
            return;
        }

        Long targetUserId;
        try {
            targetUserId = Long.parseLong(parts[1]);
        } catch (NumberFormatException e) {
            sendMessage(chatId, "⚠️ L'ID Telegram deve essere un numero valido.");
            return;
        }

        Friend friend = friendService.findByTelegramUserId(targetUserId)
                .orElseThrow(() -> new IllegalArgumentException("Utente con ID " + targetUserId + " non trovato."));
        friendService.setActive(friend.getId(), true);
        sendMessage(chatId, "✅ Utente " + friend.getName() + " attivato con successo.");
        notificationService.notifyFriend(friend, "Account riattivato",
                "✅ Sei stato reinserito da Antonio nella lista Spotify.");
    }

    private void handlePagamento(Long chatId, String messageText) {
        String[] parts = messageText.split("\\s+");
        if (parts.length != 2) {
            sendMessage(chatId, "⚠️ Formato errato. Usa: /paga <Importo> (es: /paga 5.00 o /paga 5,00)");
            return;
        }

        Friend friend = friendService.findByTelegramUserId(chatId)
                .orElseThrow(() -> new IllegalArgumentException("Non sei registrato nel sistema. Chiedi ad Antonio di aggiungerti."));

        BigDecimal amount;
        try {
            amount = new BigDecimal(parts[1].replace(",", "."));
        } catch (NumberFormatException e) {
            sendMessage(chatId, "⚠️ L'importo deve essere un numero valido (es: 5.00 o 5,00).");
            return;
        }

        paymentRequestService.createRequest(friend.getId(), amount);
        sendMessage(chatId, "⏳ Richiesta inviata ad Antonio. Il tuo saldo verrà aggiornato non appena lui confermerà il ricevimento del pagamento.");
    }

    private void handleCallbackQuery(Update update) {
        var callbackQuery = update.getCallbackQuery();
        if (callbackQuery == null || callbackQuery.getData() == null) {
            return;
        }

        try {
            AnswerCallbackQuery answer = new AnswerCallbackQuery();
            answer.setCallbackQueryId(callbackQuery.getId());
            execute(answer);
        } catch (TelegramApiException e) {
            logger.error("Errore nell'invio di AnswerCallbackQuery", e);
        }

        Long clickerId = callbackQuery.getFrom() != null ? callbackQuery.getFrom().getId() : null;
        Long messageChatId = callbackQuery.getMessage() != null ? callbackQuery.getMessage().getChatId() : null;
        Integer messageId = callbackQuery.getMessage() != null ? callbackQuery.getMessage().getMessageId() : null;

        boolean isAuthorized = (clickerId != null && clickerId.equals(adminId))
                || (messageChatId != null && messageChatId.equals(adminId));
        if (!isAuthorized) {
            if (clickerId != null) {
                sendMessage(clickerId, "Solo l'admin può inviare questa risposta!!");
            }
            return;
        }

        String[] parts = callbackQuery.getData().split(":");
        if (parts.length < 2) {
            return;
        }

        String action = parts[0];
        Long requestId;
        try {
            requestId = Long.parseLong(parts[1]);
        } catch (NumberFormatException e) {
            logger.error("CallbackData non valido: {}", callbackQuery.getData(), e);
            return;
        }

        try {
            if ("APPROVE".equals(action)) {
                PaymentRequest resolved = paymentRequestService.approveRequest(requestId);
                updateAdminMessage(messageId, "✅ *PAGAMENTO CONFERMATO*\n\n👤 *Utente*: " + resolved.getFriend().getName() + "\n💰 *Importo*: " + resolved.getAmount() + "€");
            } else if ("REJECT".equals(action)) {
                PaymentRequest resolved = paymentRequestService.rejectRequest(requestId);
                updateAdminMessage(messageId, "❌ *PAGAMENTO RIFIUTATO*\n\n👤 *Utente*: " + resolved.getFriend().getName() + "\n💰 *Importo*: " + resolved.getAmount() + "€");
            }
        } catch (IllegalStateException e) {
            updateAdminMessage(messageId, "ℹ️ Richiesta #" + requestId + " già gestita in precedenza.");
        } catch (Exception e) {
            logger.error("Errore nella gestione della callback {}", callbackQuery.getData(), e);
            sendMessage(adminId, "❌ Errore: " + e.getMessage());
        }
    }

    private void updateAdminMessage(Integer messageId, String text) {
        if (messageId == null) {
            return;
        }
        try {
            EditMessageText editMsg = new EditMessageText();
            editMsg.setChatId(String.valueOf(adminId));
            editMsg.setMessageId(messageId);
            editMsg.setText(text);
            editMsg.setParseMode("Markdown");
            execute(editMsg);
        } catch (TelegramApiException e) {
            logger.error("Errore durante EditMessageText", e);
        }
    }
}

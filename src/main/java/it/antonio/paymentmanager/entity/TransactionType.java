package it.antonio.paymentmanager.entity;

public enum TransactionType {
    MONTHLY_FEE,        // Quota mensile addebitata
    PAYMENT,            // Pagamento ricevuto che riduce il debito
    ADJUSTMENT          // Rettifica manuale del saldo (/set o saldo iniziale)
}

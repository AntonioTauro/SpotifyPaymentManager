package it.antonio.paymentmanager.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

@Entity
@Table(name = "friends")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Friend {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(unique = true)
    private Long telegramUserId;

    @Column(unique = true, nullable = false, length = 64)
    private String accessToken;

    @Column(length = 128)
    private String passwordHash;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal balance;

    @Column(nullable = false)
    private Boolean active;

    @Column(nullable = false)
    @Builder.Default
    private Boolean admin = false;

    @Column(length = 7)
    private String lastChargedMonth;

    public boolean isAdmin() {
        return Boolean.TRUE.equals(admin);
    }

    public boolean isActive() {
        return Boolean.TRUE.equals(active);
    }

    public boolean hasTelegram() {
        return telegramUserId != null && telegramUserId > 0;
    }
}

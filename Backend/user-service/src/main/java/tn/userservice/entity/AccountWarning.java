package tn.userservice.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** Un avertissement par signalement accepte ; reportId unique rend la demande rejouable. */
@Entity
@Table(name = "account_warnings")
public class AccountWarning {
    @Id
    private Long reportId;
    @Column(nullable = false)
    private Long userId;
    @Column(nullable = false, length = 500)
    private String reason;
    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    protected AccountWarning() {}
    public AccountWarning(Long reportId, Long userId, String reason) {
        this.reportId = reportId;
        this.userId = userId;
        this.reason = reason;
    }
    public Long getUserId() { return userId; }
}

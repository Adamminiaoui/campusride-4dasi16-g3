package tn.campusride.vehicle.entity;

import jakarta.persistence.*;

/** Derniere version connue du compte d'un conducteur : ignore un evenement plus ancien arrive en retard. */
@Entity
@Table(name = "driver_accounts")
public class DriverAccount {
    @Id
    private Long userId;
    @Column(nullable = false)
    private long accountVersion;

    protected DriverAccount() {}
    public DriverAccount(Long userId) { this.userId = userId; }
    public long getAccountVersion() { return accountVersion; }
    public void setAccountVersion(long accountVersion) { this.accountVersion = accountVersion; }
}

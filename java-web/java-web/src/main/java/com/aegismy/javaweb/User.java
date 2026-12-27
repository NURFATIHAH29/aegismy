package com.aegismy.javaweb;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(name = "is_adult_confirmed", nullable = false)
    private boolean isAdultConfirmed;

    @Column(name = "is_verified", nullable = false)
    private boolean isVerified = false;

    @Column(name = "verification_token")
    private String verificationToken;

    @Column(name = "verification_expiry")
    private LocalDateTime verificationExpiry;

    @Column(name = "reset_token")
    private String resetToken;

    @Column(name = "reset_expiry")
    private LocalDateTime resetExpiry;

    public User() {}

    public User(String email, String passwordHash, boolean isAdultConfirmed) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.isAdultConfirmed = isAdultConfirmed;
        this.isVerified = false;
    }

    public Long getId() { return id; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public boolean isAdultConfirmed() { return isAdultConfirmed; }
    public void setAdultConfirmed(boolean adultConfirmed) { isAdultConfirmed = adultConfirmed; }
    public boolean isVerified() { return isVerified; }
    public void setVerified(boolean verified) { isVerified = verified; }
    public String getVerificationToken() { return verificationToken; }
    public void setVerificationToken(String verificationToken) { this.verificationToken = verificationToken; }
    public LocalDateTime getVerificationExpiry() { return verificationExpiry; }
    public void setVerificationExpiry(LocalDateTime verificationExpiry) { this.verificationExpiry = verificationExpiry; }
    public String getResetToken() { return resetToken; }
    public void setResetToken(String resetToken) { this.resetToken = resetToken; }
    public LocalDateTime getResetExpiry() { return resetExpiry; }
    public void setResetExpiry(LocalDateTime resetExpiry) { this.resetExpiry = resetExpiry; }
}
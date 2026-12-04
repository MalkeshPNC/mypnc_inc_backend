package com.pnc.masters.revchange;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.Objects;

@Entity
@Table(name = "tblnc_rev_change_approvals")
@IdClass(RevChangeApproval.Key.class)
public class RevChangeApproval {

    @Id
    @Column(name = "request_id")
    private Long requestId;

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(nullable = false)
    private boolean notified;

    @Column(nullable = false)
    private boolean emailed;

    @Column(length = 320)
    private String email;

    @Column(name = "email_error", length = 500)
    private String emailError;

    @Column(length = 20)
    private String decision;

    @Column(name = "approved_at")
    private LocalDateTime approvedAt;

    public Long getRequestId() { return requestId; }
    public void setRequestId(Long requestId) { this.requestId = requestId; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public boolean isNotified() { return notified; }
    public void setNotified(boolean notified) { this.notified = notified; }
    public boolean isEmailed() { return emailed; }
    public void setEmailed(boolean emailed) { this.emailed = emailed; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getEmailError() { return emailError; }
    public void setEmailError(String emailError) { this.emailError = emailError; }
    public String getDecision() { return decision; }
    public void setDecision(String decision) { this.decision = decision; }
    public LocalDateTime getApprovedAt() { return approvedAt; }
    public void setApprovedAt(LocalDateTime approvedAt) { this.approvedAt = approvedAt; }

    public static class Key implements Serializable {
        private Long requestId;
        private Long userId;

        public Key() {
        }

        public Key(Long requestId, Long userId) {
            this.requestId = requestId;
            this.userId = userId;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof Key key)) {
                return false;
            }
            return Objects.equals(requestId, key.requestId) && Objects.equals(userId, key.userId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(requestId, userId);
        }
    }
}

package com.pnc.masters.revchange;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "tblnc_rev_change_requests")
public class RevChangeRequest {

    public static final String WAITING_APPROVAL = "WAITING_APPROVAL";
    public static final String APPROVED = "APPROVED";
    public static final String REJECTED = "REJECTED";
    public static final String QUOTE_WAITING = "WAITING_FOR_APPROVAL";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "request_id")
    private Long requestId;

    @Column(name = "nc_id", nullable = false)
    private Long ncId;

    @Column(name = "nc_number", nullable = false, length = 80)
    private String ncNumber;

    private Long qid;

    @Column(name = "pcb_part_number", length = 120)
    private String pcbPartNumber;

    @Column(name = "pcb_rev", length = 40)
    private String pcbRev;

    @Column(name = "pcb_new_rev", nullable = false, length = 40)
    private String pcbNewRev;

    @Column(name = "pcba_part_number", length = 120)
    private String pcbaPartNumber;

    @Column(name = "pcba_rev", length = 40)
    private String pcbaRev;

    @Column(name = "pcba_new_rev", nullable = false, length = 40)
    private String pcbaNewRev;

    @Column(name = "pcb_decision", nullable = false, columnDefinition = "TEXT")
    private String pcbDecision;

    @Column(name = "assy_decision", nullable = false, columnDefinition = "TEXT")
    private String assyDecision;

    @Column(name = "pcb_keep_reason", columnDefinition = "TEXT")
    private String pcbKeepReason;

    @Column(name = "assy_part_changes", columnDefinition = "TEXT")
    private String assyPartChanges;

    @Column(name = "assy_keep_reason", columnDefinition = "TEXT")
    private String assyKeepReason;

    @Column(columnDefinition = "TEXT")
    private String answers;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(name = "assign_new", nullable = false)
    private boolean assignNew;

    @Column(name = "quote_update", length = 40)
    private String quoteUpdate;

    @Column(name = "quote_updated", nullable = false)
    private boolean quoteUpdated;

    @Column(name = "quote_update_error", length = 500)
    private String quoteUpdateError;

    @Column(nullable = false, length = 40)
    private String status;

    @Column(name = "task_id")
    private Long taskId;

    @Column(name = "new_nc_id")
    private Long newNcId;

    @Column(name = "created_by", nullable = false)
    private Long createdBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "approved_at")
    private LocalDateTime approvedAt;

    public Long getRequestId() { return requestId; }
    public void setRequestId(Long requestId) { this.requestId = requestId; }
    public Long getNcId() { return ncId; }
    public void setNcId(Long ncId) { this.ncId = ncId; }
    public String getNcNumber() { return ncNumber; }
    public void setNcNumber(String ncNumber) { this.ncNumber = ncNumber; }
    public Long getQid() { return qid; }
    public void setQid(Long qid) { this.qid = qid; }
    public String getPcbPartNumber() { return pcbPartNumber; }
    public void setPcbPartNumber(String pcbPartNumber) { this.pcbPartNumber = pcbPartNumber; }
    public String getPcbRev() { return pcbRev; }
    public void setPcbRev(String pcbRev) { this.pcbRev = pcbRev; }
    public String getPcbNewRev() { return pcbNewRev; }
    public void setPcbNewRev(String pcbNewRev) { this.pcbNewRev = pcbNewRev; }
    public String getPcbaPartNumber() { return pcbaPartNumber; }
    public void setPcbaPartNumber(String pcbaPartNumber) { this.pcbaPartNumber = pcbaPartNumber; }
    public String getPcbaRev() { return pcbaRev; }
    public void setPcbaRev(String pcbaRev) { this.pcbaRev = pcbaRev; }
    public String getPcbaNewRev() { return pcbaNewRev; }
    public void setPcbaNewRev(String pcbaNewRev) { this.pcbaNewRev = pcbaNewRev; }
    public String getPcbDecision() { return pcbDecision; }
    public void setPcbDecision(String pcbDecision) { this.pcbDecision = pcbDecision; }
    public String getAssyDecision() { return assyDecision; }
    public void setAssyDecision(String assyDecision) { this.assyDecision = assyDecision; }
    public String getPcbKeepReason() { return pcbKeepReason; }
    public void setPcbKeepReason(String pcbKeepReason) { this.pcbKeepReason = pcbKeepReason; }
    public String getAssyPartChanges() { return assyPartChanges; }
    public void setAssyPartChanges(String assyPartChanges) { this.assyPartChanges = assyPartChanges; }
    public String getAssyKeepReason() { return assyKeepReason; }
    public void setAssyKeepReason(String assyKeepReason) { this.assyKeepReason = assyKeepReason; }
    public String getAnswers() { return answers; }
    public void setAnswers(String answers) { this.answers = answers; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public boolean isAssignNew() { return assignNew; }
    public void setAssignNew(boolean assignNew) { this.assignNew = assignNew; }
    public String getQuoteUpdate() { return quoteUpdate; }
    public void setQuoteUpdate(String quoteUpdate) { this.quoteUpdate = quoteUpdate; }
    public boolean isQuoteUpdated() { return quoteUpdated; }
    public void setQuoteUpdated(boolean quoteUpdated) { this.quoteUpdated = quoteUpdated; }
    public String getQuoteUpdateError() { return quoteUpdateError; }
    public void setQuoteUpdateError(String quoteUpdateError) { this.quoteUpdateError = quoteUpdateError; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Long getTaskId() { return taskId; }
    public void setTaskId(Long taskId) { this.taskId = taskId; }
    public Long getNewNcId() { return newNcId; }
    public void setNewNcId(Long newNcId) { this.newNcId = newNcId; }
    public Long getCreatedBy() { return createdBy; }
    public void setCreatedBy(Long createdBy) { this.createdBy = createdBy; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getApprovedAt() { return approvedAt; }
    public void setApprovedAt(LocalDateTime approvedAt) { this.approvedAt = approvedAt; }
}

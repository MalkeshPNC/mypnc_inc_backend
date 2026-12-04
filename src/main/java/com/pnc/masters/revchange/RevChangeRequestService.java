package com.pnc.masters.revchange;

import com.pnc.masters.ncmaster.NcMaster;
import com.pnc.masters.ncmaster.NcMasterRepository;
import com.pnc.masters.ncmaster.api.NcMasterNotFoundException;
import com.pnc.masters.notification.AppNotifier;
import com.pnc.masters.quote.QuoteRepository;
import com.pnc.masters.quote.api.QuoteNotFoundException;
import com.pnc.masters.quote.application.QuoteService;
import com.pnc.masters.quote.mail.CompanyMailbox;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pnc.masters.revchange.api.RevChangeAnswers;
import com.pnc.masters.revchange.api.RevChangeCreatedNcRequest;
import com.pnc.masters.revchange.api.RevChangeDecisionRequest;
import com.pnc.masters.revchange.api.RevChangeForbiddenException;
import com.pnc.masters.revchange.api.RevChangeNotFoundException;
import com.pnc.masters.revchange.api.RevChangeRequestCreate;
import com.pnc.masters.revchange.api.RevChangeRequestResponse;
import com.pnc.masters.revchange.api.RevChangeReviewerResponse;
import com.pnc.masters.revchange.api.RevChangeValidationException;
import com.pnc.masters.security.AppUser;
import com.pnc.masters.security.AppUserRepository;
import com.pnc.masters.security.AuthService;
import com.pnc.masters.security.EmployeeGroup;
import com.pnc.masters.security.EmployeeGroupMember;
import com.pnc.masters.security.EmployeeGroupMemberRepository;
import com.pnc.masters.security.EmployeeGroupRepository;
import com.pnc.masters.task.TaskAssignee;
import com.pnc.masters.task.TaskAssigneeRepository;
import com.pnc.masters.task.api.TaskCreateRequest;
import com.pnc.masters.task.application.TaskService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@Transactional
public class RevChangeRequestService {

    static final String GROUP_NAME = "NC Rev Change Reviewer";
    private static final String GROUP_TYPE = "Task Management";
    static final String TASK_TYPE = "NC Change Request";

    private final RevChangeRequestRepository requests;
    private final RevChangeApprovalRepository approvals;
    private final NcMasterRepository ncMasters;
    private final QuoteRepository quotes;
    private final QuoteService quoteService;
    private final EmployeeGroupRepository groups;
    private final EmployeeGroupMemberRepository members;
    private final AppUserRepository users;
    private final TaskService tasks;
    private final TaskAssigneeRepository assignees;
    private final AppNotifier notifier;
    private final CompanyMailbox mail;
    private final ObjectMapper json;

    public RevChangeRequestService(RevChangeRequestRepository requests,
                                   RevChangeApprovalRepository approvals,
                                   NcMasterRepository ncMasters,
                                   QuoteRepository quotes,
                                   QuoteService quoteService,
                                   EmployeeGroupRepository groups,
                                   EmployeeGroupMemberRepository members,
                                   AppUserRepository users,
                                   TaskService tasks,
                                   TaskAssigneeRepository assignees,
                                   AppNotifier notifier,
                                   CompanyMailbox mail,
                                   ObjectMapper json) {
        this.requests = requests;
        this.approvals = approvals;
        this.ncMasters = ncMasters;
        this.quotes = quotes;
        this.quoteService = quoteService;
        this.groups = groups;
        this.members = members;
        this.users = users;
        this.tasks = tasks;
        this.assignees = assignees;
        this.notifier = notifier;
        this.mail = mail;
        this.json = json;
    }

    public RevChangeRequestResponse create(Long userId, RevChangeRequestCreate request) {
        if (request == null || request.ncId() == null) {
            throw new RevChangeValidationException("NC is required");
        }
        NcMaster nc = ncMasters.findById(request.ncId())
                .orElseThrow(() -> new NcMasterNotFoundException(request.ncId()));
        if (requests.existsByNcIdAndStatus(nc.getNcId(), RevChangeRequest.WAITING_APPROVAL)) {
            throw new RevChangeValidationException("A rev change request is already waiting for this NC.");
        }
        Long qid = request.qid();
        if (qid != null && quotes.findByQidAndIsDeletedFalse(qid).isEmpty()) {
            throw new QuoteNotFoundException(qid);
        }
        String pcbDecision = required(request.pcbDecision(), "PCB decision is required");
        String assyDecision = required(request.assyDecision(), "Assembly decision is required");
        String pcbNewRev = required(request.pcbNewRev(), "PCB new rev is required");
        String pcbaNewRev = required(request.pcbaNewRev(), "Assembly new rev is required");
        List<AppUser> reviewers = reviewers();
        boolean assignNew = RevChangeRules.assignNew(pcbDecision, assyDecision);
        boolean keepSame = qid != null && RevChangeRules.keepSameQuote(pcbDecision, assyDecision);
        String description = description(pcbDecision, pcbNewRev, assyDecision, pcbaNewRev, request);
        String title = title(nc.getNcNumber(), qid);
        var created = tasks.create(userId, new TaskCreateRequest(
                title,
                description,
                TASK_TYPE,
                "HIGH",
                null,
                nc.getNcNumber(),
                null,
                reviewers.stream().map(AppUser::getUserId).toList(),
                List.of(group().getGroupId()),
                List.of(),
                qid));
        if (reviewers.stream().anyMatch(person -> person.getUserId().equals(userId))) {
            notifier.notifyUsers(
                    List.of(userId),
                    "Task assigned",
                    title,
                    "You are assigned this NC rev change request.",
                    "/tasks");
        }
        LocalDateTime now = LocalDateTime.now();
        RevChangeRequest row = new RevChangeRequest();
        row.setNcId(nc.getNcId());
        row.setNcNumber(nc.getNcNumber());
        row.setQid(qid);
        row.setPcbPartNumber(blank(nc.getPcbPartNumber()));
        row.setPcbRev(blank(nc.getPcbRev()));
        row.setPcbNewRev(clip(pcbNewRev, 40));
        row.setPcbaPartNumber(blank(nc.getPcbaPartNumber()));
        row.setPcbaRev(blank(nc.getPcbaRev()));
        row.setPcbaNewRev(clip(pcbaNewRev, 40));
        row.setPcbDecision(RevChangeRules.plain(pcbDecision));
        row.setAssyDecision(RevChangeRules.plain(assyDecision));
        row.setPcbKeepReason(blank(request.pcbKeepReason()));
        row.setAssyPartChanges(blank(request.assyPartChanges()));
        row.setAssyKeepReason(blank(request.assyKeepReason()));
        row.setAnswers(writeAnswers(request.answers()));
        row.setDescription(description);
        row.setAssignNew(assignNew);
        row.setQuoteUpdate(keepSame ? RevChangeRequest.QUOTE_WAITING : null);
        row.setStatus(RevChangeRequest.WAITING_APPROVAL);
        row.setTaskId(created.taskId());
        row.setCreatedBy(userId);
        row.setCreatedAt(now);
        row = requests.save(row);
        List<RevChangeApproval> savedApprovals = new ArrayList<>();
        for (AppUser reviewer : reviewers) {
            RevChangeApproval approval = new RevChangeApproval();
            approval.setRequestId(row.getRequestId());
            approval.setUserId(reviewer.getUserId());
            approval.setNotified(true);
            String email = blank(reviewer.getEmail());
            approval.setEmail(email);
            if (email == null) {
                approval.setEmailed(false);
            } else {
                try {
                    notifierMail(email, title, description);
                    approval.setEmailed(true);
                } catch (RuntimeException exception) {
                    approval.setEmailed(false);
                    approval.setEmailError(limit(exception.getMessage(), 500));
                }
            }
            savedApprovals.add(approvals.save(approval));
        }
        return toResponse(row, savedApprovals, names(savedApprovals, row.getCreatedBy()), Map.of());
    }

    @Transactional(readOnly = true)
    public RevChangeRequestResponse byTask(Long taskId, Long userId) {
        RevChangeRequest row = requests.findByTaskId(taskId)
                .orElseThrow(() -> new RevChangeNotFoundException(taskId));
        boolean assignee = assignees.findByTaskIdAndUserId(taskId, userId).isPresent();
        boolean owner = userId != null && userId.equals(row.getCreatedBy());
        if (!assignee && !owner && !isSuperAdmin(userId)) {
            throw new RevChangeForbiddenException();
        }
        Map<Long, String> ncNumbers = new HashMap<>();
        if (row.getNewNcId() != null) {
            ncMasters.findById(row.getNewNcId()).ifPresent(nc -> ncNumbers.put(nc.getNcId(), nc.getNcNumber()));
        }
        List<RevChangeApproval> people = approvals.findByRequestId(row.getRequestId());
        return toResponse(row, people, names(people, row.getCreatedBy()), ncNumbers);
    }

    @Transactional(readOnly = true)
    public List<RevChangeRequestResponse> history() {
        return responses(requests.findAllByOrderByCreatedAtDescRequestIdDesc());
    }

    @Transactional(readOnly = true)
    public List<RevChangeRequestResponse> list(Long userId) {
        requireSuperAdmin(userId);
        return history();
    }

    private List<RevChangeRequestResponse> responses(List<RevChangeRequest> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        List<Long> ids = rows.stream().map(RevChangeRequest::getRequestId).toList();
        Map<Long, List<RevChangeApproval>> byRequest = new HashMap<>();
        Set<Long> userIds = new LinkedHashSet<>();
        for (RevChangeApproval approval : approvals.findByRequestIdIn(ids)) {
            byRequest.computeIfAbsent(approval.getRequestId(), key -> new ArrayList<>()).add(approval);
            userIds.add(approval.getUserId());
        }
        for (RevChangeRequest row : rows) {
            userIds.add(row.getCreatedBy());
        }
        Map<Long, String> ncNumbers = new HashMap<>();
        List<Long> newNcIds = rows.stream().map(RevChangeRequest::getNewNcId).filter(id -> id != null).distinct().toList();
        if (!newNcIds.isEmpty()) {
            for (NcMaster nc : ncMasters.findAllById(newNcIds)) {
                ncNumbers.put(nc.getNcId(), nc.getNcNumber());
            }
        }
        Map<Long, String> names = names(userIds);
        return rows.stream()
                .map(row -> toResponse(
                        row,
                        byRequest.getOrDefault(row.getRequestId(), List.of()),
                        names,
                        ncNumbers))
                .toList();
    }

    public RevChangeRequestResponse attachCreatedNc(Long requestId, Long userId, RevChangeCreatedNcRequest request) {
        requireSuperAdmin(userId);
        RevChangeRequest row = requests.findById(requestId)
                .orElseThrow(() -> new RevChangeNotFoundException(requestId));
        if (!RevChangeRequest.APPROVED.equals(row.getStatus())) {
            throw new RevChangeValidationException("Create NC is available after every reviewer has approved.");
        }
        if (!row.isAssignNew()) {
            throw new RevChangeValidationException("This request keeps the same NC.");
        }
        if (row.getNewNcId() != null) {
            throw new RevChangeValidationException("This request already has an NC.");
        }
        if (request == null || request.ncId() == null) {
            throw new RevChangeValidationException("NC is required");
        }
        NcMaster created = ncMasters.findById(request.ncId())
                .orElseThrow(() -> new NcMasterNotFoundException(request.ncId()));
        row.setNewNcId(created.getNcId());
        requests.save(row);
        return toResponse(row, approvals.findByRequestId(requestId), names(approvals.findByRequestId(requestId), row.getCreatedBy()), Map.of(created.getNcId(), created.getNcNumber()));
    }

    @Transactional
    public RevChangeRequestResponse openForNc(Long ncId) {
        RevChangeRequest row = requests
                .findFirstByNcIdAndStatusOrderByCreatedAtDescRequestIdDesc(ncId, RevChangeRequest.WAITING_APPROVAL)
                .orElseThrow(() -> new RevChangeNotFoundException(ncId));
        List<RevChangeApproval> people = approvals.findByRequestId(row.getRequestId());
        return toResponse(row, people, names(people, row.getCreatedBy()), ncNumber(row));
    }

    @Transactional
    public RevChangeRequestResponse decide(Long requestId, Long userId, RevChangeDecisionRequest request) {
        String decision = request == null ? null : request.decision();
        if (!RevChangeRequest.APPROVED.equals(decision) && !RevChangeRequest.REJECTED.equals(decision)) {
            throw new RevChangeValidationException("Choose Approve or Reject.");
        }
        RevChangeRequest row = requests.findById(requestId)
                .orElseThrow(() -> new RevChangeNotFoundException(requestId));
        if (!RevChangeRequest.WAITING_APPROVAL.equals(row.getStatus())) {
            throw new RevChangeValidationException("This request already has a decision.");
        }
        List<RevChangeApproval> people = approvals.findByRequestId(requestId);
        RevChangeApproval mine = null;
        for (RevChangeApproval person : people) {
            if (userId.equals(person.getUserId())) {
                mine = person;
            }
        }
        if (mine == null) {
            throw new RevChangeForbiddenException();
        }
        if (mine.getDecision() != null) {
            throw new RevChangeValidationException("You already answered this request.");
        }
        mine.setDecision(decision);
        mine.setApprovedAt(LocalDateTime.now());
        approvals.save(mine);
        if (RevChangeRequest.REJECTED.equals(decision)) {
            row.setStatus(RevChangeRequest.REJECTED);
            row.setApprovedAt(LocalDateTime.now());
            requests.save(row);
        } else if (!people.isEmpty() && people.stream().allMatch(person -> RevChangeRequest.APPROVED.equals(person.getDecision()))) {
            row.setStatus(RevChangeRequest.APPROVED);
            row.setApprovedAt(LocalDateTime.now());
            if (RevChangeRules.keepSameQuote(row.getPcbDecision(), row.getAssyDecision())) {
                applyKeptNc(row);
                if (RevChangeRequest.QUOTE_WAITING.equals(row.getQuoteUpdate()) && row.getQid() != null) {
                    try {
                        quoteService.applyKeptRevisions(row.getQid(), row.getPcbNewRev(), row.getPcbaNewRev(), userId);
                        row.setQuoteUpdated(true);
                        row.setQuoteUpdateError(null);
                    } catch (RuntimeException exception) {
                        row.setQuoteUpdated(false);
                        row.setQuoteUpdateError(limit(exception.getMessage(), 500));
                    }
                }
            }
            requests.save(row);
        }
        return toResponse(row, people, names(people, row.getCreatedBy()), ncNumber(row));
    }

    private void applyKeptNc(RevChangeRequest row) {
        ncMasters.findById(row.getNcId()).ifPresent(nc -> {
            nc.setPcbRev(blank(row.getPcbNewRev()));
            nc.setPcbaRev(blank(row.getPcbaNewRev()));
            ncMasters.save(nc);
        });
    }

    private Map<Long, String> ncNumber(RevChangeRequest row) {
        if (row.getNewNcId() == null) {
            return Map.of();
        }
        return ncMasters.findById(row.getNewNcId())
                .map(nc -> Map.of(nc.getNcId(), nc.getNcNumber()))
                .orElseGet(Map::of);
    }

    private void notifierMail(String email, String title, String description) {
        mail.sendPlain(email, title, description);
    }

    private List<AppUser> reviewers() {
        EmployeeGroup found = group();
        List<Long> ids = members.findByGroupIdIn(List.of(found.getGroupId())).stream()
                .map(EmployeeGroupMember::getUserId)
                .distinct()
                .toList();
        List<AppUser> people = users.findAllById(ids).stream()
                .filter(AppUser::isEnabled)
                .sorted(Comparator.comparing(AppUser::getDisplayName, String.CASE_INSENSITIVE_ORDER))
                .toList();
        if (people.isEmpty()) {
            throw new RevChangeValidationException("NC Rev Change Reviewer has no one to assign.");
        }
        return people;
    }

    private EmployeeGroup group() {
        return groups.findFirstByNameIgnoreCaseAndDeletedFalse(GROUP_NAME)
                .filter(group -> GROUP_TYPE.equalsIgnoreCase(group.getType() == null ? "" : group.getType().trim()))
                .orElseThrow(() -> new RevChangeValidationException("The NC Rev Change Reviewer group was not found."));
    }

    private void requireSuperAdmin(Long userId) {
        if (!isSuperAdmin(userId)) {
            throw new RevChangeForbiddenException();
        }
    }

    private boolean isSuperAdmin(Long userId) {
        if (userId == null) {
            return false;
        }
        return users.findById(userId)
                .map(user -> user.getRoles().stream()
                        .anyMatch(role -> AuthService.ROLE_SUPER_ADMIN.equals(role.getRoleCode())))
                .orElse(false);
    }

    private String writeAnswers(RevChangeAnswers answers) {
        if (answers == null) {
            return null;
        }
        try {
            return json.writeValueAsString(answers);
        } catch (JsonProcessingException exception) {
            throw new RevChangeValidationException("The request answers could not be saved.");
        }
    }

    private RevChangeAnswers readAnswers(String answers) {
        if (answers == null || answers.isBlank()) {
            return null;
        }
        try {
            return json.readValue(answers, RevChangeAnswers.class);
        } catch (JsonProcessingException exception) {
            return null;
        }
    }

    private Map<Long, String> names(List<RevChangeApproval> people, Long createdBy) {
        Set<Long> ids = new LinkedHashSet<>();
        for (RevChangeApproval person : people) {
            ids.add(person.getUserId());
        }
        if (createdBy != null) {
            ids.add(createdBy);
        }
        return names(ids);
    }

    private Map<Long, String> names(Set<Long> ids) {
        Map<Long, String> names = new HashMap<>();
        if (ids.isEmpty()) {
            return names;
        }
        for (AppUser user : users.findAllById(ids)) {
            names.put(user.getUserId(), user.getDisplayName());
        }
        return names;
    }

    private RevChangeRequestResponse toResponse(RevChangeRequest row,
                                                List<RevChangeApproval> people,
                                                Map<Long, String> names,
                                                Map<Long, String> ncNumbers) {
        Map<Long, TaskAssignee> notes = new HashMap<>();
        if (row.getTaskId() != null) {
            for (TaskAssignee assignee : assignees.findByTaskIdIn(List.of(row.getTaskId()))) {
                notes.put(assignee.getUserId(), assignee);
            }
        }
        List<RevChangeReviewerResponse> reviewers = people.stream()
                .sorted(Comparator.comparing(person -> names.getOrDefault(person.getUserId(), ""), String.CASE_INSENSITIVE_ORDER))
                .map(person -> {
                    TaskAssignee note = notes.get(person.getUserId());
                    return new RevChangeReviewerResponse(
                        person.getUserId(),
                        names.getOrDefault(person.getUserId(), "Unknown"),
                        person.isNotified(),
                        person.isEmailed(),
                        person.getEmail(),
                        person.getEmailError(),
                        person.getDecision(),
                        person.getApprovedAt(),
                        note == null ? null : note.getComment(),
                        note == null ? null : note.getStatus());
                })
                .toList();
        return new RevChangeRequestResponse(
                row.getRequestId(),
                row.getNcId(),
                row.getNcNumber(),
                row.getQid(),
                row.getPcbPartNumber(),
                row.getPcbRev(),
                row.getPcbNewRev(),
                row.getPcbaPartNumber(),
                row.getPcbaRev(),
                row.getPcbaNewRev(),
                row.getPcbDecision(),
                row.getAssyDecision(),
                row.getPcbKeepReason(),
                row.getAssyPartChanges(),
                row.getAssyKeepReason(),
                readAnswers(row.getAnswers()),
                row.getDescription(),
                row.isAssignNew(),
                row.getQuoteUpdate(),
                row.isQuoteUpdated(),
                row.getQuoteUpdateError(),
                row.getStatus(),
                row.getTaskId(),
                row.getNewNcId(),
                row.getNewNcId() == null ? null : ncNumbers.get(row.getNewNcId()),
                names.getOrDefault(row.getCreatedBy(), "Unknown"),
                row.getCreatedAt(),
                row.getApprovedAt(),
                reviewers);
    }

    private static String title(String ncNumber, Long qid) {
        String title = "NC Rev Change Request - " + ncNumber;
        if (qid != null) {
            title = title + " - (QID " + qid + ")";
        }
        return title;
    }

    private static String description(String pcbDecision,
                                      String pcbNewRev,
                                      String assyDecision,
                                      String pcbaNewRev,
                                      RevChangeRequestCreate request) {
        StringBuilder text = new StringBuilder();
        text.append("PCB: ").append(RevChangeRules.plain(pcbDecision))
                .append(". New PCB rev ").append(pcbNewRev.trim()).append(".\n");
        text.append("Assembly: ").append(RevChangeRules.plain(assyDecision))
                .append(". New Assy rev ").append(pcbaNewRev.trim()).append(".");
        appendNote(text, "PCB comments", request.pcbKeepReason());
        appendNote(text, "BOM / alternate part changes", request.assyPartChanges());
        appendNote(text, "Assembly comments", request.assyKeepReason());
        text.append("\nUse Approve or Reject under your comment.");
        return text.toString();
    }

    private static void appendNote(StringBuilder text, String label, String value) {
        String note = blank(value);
        if (note != null) {
            text.append('\n').append(label).append(": ").append(note);
        }
    }

    private static String required(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new RevChangeValidationException(message);
        }
        return value.trim();
    }

    private static String blank(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private static String clip(String value, int max) {
        String trimmed = value.trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }

    private static String limit(String value, int max) {
        if (value == null || value.isBlank()) {
            return "The email could not be sent.";
        }
        String trimmed = value.trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }
}

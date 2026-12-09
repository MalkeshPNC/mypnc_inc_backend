package com.pnc.masters.ncmaster;

import com.pnc.masters.ncmaster.api.NcMasterHistoryResponse;
import com.pnc.masters.ncmaster.api.NcMasterNotFoundException;
import com.pnc.masters.ncmaster.api.NcMasterPageResponse;
import com.pnc.masters.ncmaster.api.NcMasterRequest;
import com.pnc.masters.ncmaster.api.NcMasterResponse;
import com.pnc.masters.ncmaster.api.NcPartMatchResponse;
import com.pnc.masters.quote.Quote;
import com.pnc.masters.quote.QuoteRepository;
import com.pnc.masters.revchange.RevChangeRequest;
import com.pnc.masters.revchange.RevChangeRequestRepository;
import com.pnc.masters.quote.api.QuoteLinkResponse;
import com.pnc.masters.ncmaster.api.NcMasterValidationException;
import com.pnc.masters.ncmaster.api.NcNumberAvailabilityResponse;
import com.pnc.masters.ncmaster.api.NcNumberExistsException;
import com.pnc.masters.ncmaster.api.PcbaNoteLookupResponse;
import com.pnc.masters.security.AppUser;
import com.pnc.masters.security.AppUserRepository;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
@Transactional
public class NcMasterService {

    private static final int PAGE_SIZE = 50;

    private final NcMasterRepository ncMasterRepository;
    private final PcbaNoteRepository pcbaNoteRepository;
    private final AppUserRepository userRepository;
    private final QuoteRepository quoteRepository;
    private final RevChangeRequestRepository revChangeRequests;
    private final NcMasterHistoryRepository historyRepository;

    public NcMasterService(
            NcMasterRepository ncMasterRepository,
            PcbaNoteRepository pcbaNoteRepository,
            AppUserRepository userRepository,
            QuoteRepository quoteRepository,
            RevChangeRequestRepository revChangeRequests,
            NcMasterHistoryRepository historyRepository
    ) {
        this.ncMasterRepository = ncMasterRepository;
        this.pcbaNoteRepository = pcbaNoteRepository;
        this.userRepository = userRepository;
        this.quoteRepository = quoteRepository;
        this.revChangeRequests = revChangeRequests;
        this.historyRepository = historyRepository;
    }

    @Transactional(readOnly = true)
    public List<NcMasterResponse> findAll() {
        List<NcMaster> records = ncMasterRepository.findAllByOrderByCreatedAtDesc();
        Map<String, String> notes = notesByPart();
        Map<Long, Integer> quotes = quoteCounts(records);
        Set<Long> pending = new HashSet<>(revChangeRequests.findNcIdsByStatus(RevChangeRequest.WAITING_APPROVAL));
        return records.stream()
                .map(record -> toResponse(
                        record,
                        notes.get(partKey(record.getPcbaPartNumber())),
                        quotes.getOrDefault(record.getNcId(), 0),
                        pending.contains(record.getNcId())))
                .toList();
    }

    /**
     * One page of NC masters. {@code field} is ncNumber, pcbPartNumber, or
     * pcbaPartNumber. An NC search also matches a trailing A on either side.
     */
    @Transactional(readOnly = true)
    public NcMasterPageResponse page(int page, Integer size, String field, String query) {
        int pageSize = size == null || size < 1 || size > PAGE_SIZE ? PAGE_SIZE : size;
        int pageIndex = Math.max(page, 0);
        Page<NcMaster> result = ncMasterRepository.findAll(
                pageSpec(field, query),
                PageRequest.of(pageIndex, pageSize, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("ncId")))
        );
        List<NcMaster> records = result.getContent();
        Map<String, String> notes = notesFor(records);
        Map<Long, Integer> quotes = quoteCounts(records);
        Set<Long> pending = new HashSet<>(revChangeRequests.findNcIdsByStatus(RevChangeRequest.WAITING_APPROVAL));
        List<NcMasterResponse> items = records.stream()
                .map(record -> toResponse(
                        record,
                        notes.get(partKey(record.getPcbaPartNumber())),
                        quotes.getOrDefault(record.getNcId(), 0),
                        pending.contains(record.getNcId())))
                .toList();
        return new NcMasterPageResponse(items, result.getTotalElements(), pageIndex, pageSize);
    }

    /** One NC for an open quote, looked up by the number stored on that quote. */
    @Transactional(readOnly = true)
    public NcMasterResponse findByNumber(String ncNumber) {
        String normalized = normalizeNumber(ncNumber == null ? "" : ncNumber);
        NcMaster record = ncMasterRepository.findByNcNumberIgnoreCase(normalized)
                .orElseThrow(() -> new NcMasterNotFoundException(normalized));
        String pcbaNotes = record.getPcbaPartNumber() == null
                ? null
                : pcbaNoteRepository.findByPcbaPartNumberIgnoreCase(record.getPcbaPartNumber())
                        .map(PcbaNote::getPcbaNotes)
                        .orElse(null);
        return toResponse(record, pcbaNotes, quoteCount(record), pendingRevChange(record.getNcId()));
    }

    @Transactional(readOnly = true)
    public List<QuoteLinkResponse> quotes(Long ncId) {
        NcMaster record = ncMasterRepository.findById(ncId)
                .orElseThrow(() -> new NcMasterNotFoundException(ncId));
        return quotesFor(record).stream()
                .map(quote -> new QuoteLinkResponse(
                        quote.getQid(),
                        quote.getQuoteNumber(),
                        quote.getStatus(),
                        quote.getCustomerName(),
                        quote.getCreateDate()))
                .toList();
    }

    /**
     * Live duplicate check for the NC form, so concurrent editors see a collision
     * before they submit rather than getting a conflict from {@link #create}.
     */
    @Transactional(readOnly = true)
    public NcNumberAvailabilityResponse checkNcNumber(String ncNumber, Long excludeNcId) {
        String normalized = normalizeNumber(ncNumber);
        if (normalized.isEmpty()) {
            return new NcNumberAvailabilityResponse(normalized, false);
        }
        boolean exists = excludeNcId == null
                ? ncMasterRepository.existsByNcNumberIgnoreCase(normalized)
                : ncMasterRepository.existsByNcNumberIgnoreCaseAndNcIdNot(normalized, excludeNcId);
        return new NcNumberAvailabilityResponse(normalized, exists);
    }

    @Transactional(readOnly = true)
    public List<NcPartMatchResponse> similar(String field, String partNumber, Long excludeNcId) {
        boolean pcb = "pcb".equalsIgnoreCase(field == null ? "" : field.trim());
        boolean pcba = "pcba".equalsIgnoreCase(field == null ? "" : field.trim());
        if (!pcb && !pcba) {
            throw new NcMasterValidationException("That part field is not recognized.");
        }
        if (PartNumberSimilarity.compact(partNumber).length() < PartNumberSimilarity.MIN_QUERY_LENGTH) {
            return List.of();
        }
        List<Object[]> records = ncMasterRepository.findPartRows();
        if (records == null || records.isEmpty()) {
            return List.of();
        }
        Set<Long> pending = new HashSet<>(revChangeRequests.findNcIdsByStatus(RevChangeRequest.WAITING_APPROVAL));
        return records.stream()
                .map(NcPartRow::from)
                .filter(record -> record != null && (excludeNcId == null || !excludeNcId.equals(record.ncId())))
                .map(record -> match(record, pcb ? record.pcbPartNumber() : record.pcbaPartNumber(),
                        pcb ? record.pcbRev() : record.pcbaRev(), partNumber, pending.contains(record.ncId())))
                .filter(match -> match != null && match.percent() >= PartNumberSimilarity.MIN_PERCENT)
                .sorted(Comparator.comparingInt(NcPartMatchResponse::percent).reversed()
                        .thenComparing(NcPartMatchResponse::ncNumber, Comparator.nullsLast(String::compareTo)))
                .limit(3)
                .toList();
    }

    @Transactional(readOnly = true)
    public PcbaNoteLookupResponse lookupPcbaNote(String partNumber) {
        String part = blankToNull(partNumber);
        if (part == null) {
            return new PcbaNoteLookupResponse(false, null, "", null);
        }
        return pcbaNoteRepository.findByPcbaPartNumberIgnoreCase(part)
                .map(note -> new PcbaNoteLookupResponse(true, note.getPcbaNoteId(), note.getPcbaPartNumber(), note.getPcbaNotes()))
                .orElseGet(() -> new PcbaNoteLookupResponse(false, null, part, null));
    }

    public NcMasterResponse create(NcMasterRequest request, Long userId) {
        String ncNumber = normalizeNumber(request.ncNumber());
        if (ncMasterRepository.existsByNcNumberIgnoreCase(ncNumber)) {
            throw new NcNumberExistsException(ncNumber);
        }
        NcMaster record = new NcMaster();
        applyRequest(record, request, ncNumber);
        AppUser user = userRepository.findById(userId).orElse(null);
        record.setCreatedByUserId(user == null ? null : user.getUserId());
        record.setCreatedBy(user == null ? "Unknown" : user.getDisplayName());
        NcMaster saved = ncMasterRepository.save(record);
        String pcbaNotes = syncPcbaNotes(saved.getPcbaPartNumber(), request.pcbaNotes());
        logChanges(saved.getNcId(), userId, List.of(new FieldChange("Created", null, saved.getNcNumber())));
        return toResponse(saved, pcbaNotes, 0, false);
    }

    public NcMasterResponse update(Long id, NcMasterRequest request, Long userId) {
        NcMaster record = ncMasterRepository.findById(id).orElseThrow(() -> new NcMasterNotFoundException(id));
        boolean pendingRequest = pendingRevChange(record.getNcId());
        String ncNumber = pendingRequest ? record.getNcNumber() : normalizeNumber(request.ncNumber());
        if (!pendingRequest && ncMasterRepository.existsByNcNumberIgnoreCaseAndNcIdNot(ncNumber, id)) {
            throw new NcNumberExistsException(ncNumber);
        }
        boolean usedOnQuote = quoteCount(record) > 0;
        String pcbPartNumber = record.getPcbPartNumber();
        String pcbRev = record.getPcbRev();
        String pcbaPartNumber = record.getPcbaPartNumber();
        String pcbaRev = record.getPcbaRev();
        List<FieldChange> changes = new ArrayList<>();
        changes.add(new FieldChange("NC Number", record.getNcNumber(), ncNumber));
        changes.add(new FieldChange("Notes", record.getNotes(), blankToNull(request.notes())));
        changes.add(new FieldChange("NC Alert", record.getNcAlert(), blankToNull(request.ncAlert())));
        if (!usedOnQuote && !pendingRequest) {
            changes.add(new FieldChange("PCB Part Number", pcbPartNumber, blankToNull(request.pcbPartNumber())));
            changes.add(new FieldChange("PCB Rev", pcbRev, blankToNull(request.pcbRev())));
            changes.add(new FieldChange("PCBA Part Number", pcbaPartNumber, blankToNull(request.pcbaPartNumber())));
            changes.add(new FieldChange("PCBA Rev", pcbaRev, blankToNull(request.pcbaRev())));
        }
        applyRequest(record, request, ncNumber);
        if (usedOnQuote || pendingRequest) {
            record.setPcbPartNumber(pcbPartNumber);
            record.setPcbRev(pcbRev);
            record.setPcbaPartNumber(pcbaPartNumber);
            record.setPcbaRev(pcbaRev);
        }
        NcMaster saved = ncMasterRepository.save(record);
        if (request.pcbaNotes() != null && saved.getPcbaPartNumber() != null) {
            String previousNotes = pcbaNoteRepository.findByPcbaPartNumberIgnoreCase(saved.getPcbaPartNumber())
                    .map(PcbaNote::getPcbaNotes)
                    .orElse(null);
            changes.add(new FieldChange("PCBA Notes", previousNotes, blankToNull(request.pcbaNotes())));
        }
        String pcbaNotes = syncPcbaNotes(saved.getPcbaPartNumber(), request.pcbaNotes());
        logChanges(saved.getNcId(), userId, changes);
        return toResponse(saved, pcbaNotes, quoteCount(saved), pendingRevChange(saved.getNcId()));
    }

    /** Newest first. Empty for an NC that has not been saved since logging started. */
    @Transactional(readOnly = true)
    public List<NcMasterHistoryResponse> history(Long ncId) {
        if (!ncMasterRepository.existsById(ncId)) {
            throw new NcMasterNotFoundException(ncId);
        }
        return historyRepository.findAllByNcIdOrderByChangedAtDescHistoryIdDesc(ncId).stream()
                .map(row -> new NcMasterHistoryResponse(
                        row.getHistoryId(),
                        row.getFieldName(),
                        row.getOldValue(),
                        row.getNewValue(),
                        row.getChangedByUserId(),
                        row.getChangedByName(),
                        row.getChangedAt()))
                .toList();
    }

    /** Rev-change approval that keeps the same NC and writes the new revs. */
    public void applyKeptRevisions(Long ncId, String pcbRev, String pcbaRev, Long userId) {
        NcMaster record = ncMasterRepository.findById(ncId).orElse(null);
        if (record == null) {
            return;
        }
        String nextPcb = blankToNull(pcbRev);
        String nextPcba = blankToNull(pcbaRev);
        List<FieldChange> changes = List.of(
                new FieldChange("PCB Rev", record.getPcbRev(), nextPcb),
                new FieldChange("PCBA Rev", record.getPcbaRev(), nextPcba));
        if (changes.stream().noneMatch(change -> !sameValue(change.oldValue(), change.newValue()))) {
            return;
        }
        record.setPcbRev(nextPcb);
        record.setPcbaRev(nextPcba);
        ncMasterRepository.save(record);
        logChanges(record.getNcId(), userId, changes);
    }

    private static NcPartMatchResponse match(NcPartRow record, String partNumber, String rev, String query, boolean pendingRevChange) {
        if (partNumber == null || partNumber.isBlank()) {
            return null;
        }
        return new NcPartMatchResponse(
                record.ncId(),
                record.ncNumber(),
                partNumber,
                rev,
                PartNumberSimilarity.percent(query, partNumber),
                pendingRevChange);
    }

    private Map<String, String> notesFor(List<NcMaster> records) {
        List<String> parts = records.stream()
                .map(record -> partKey(record.getPcbaPartNumber()))
                .filter(part -> !part.isEmpty())
                .distinct()
                .toList();
        if (parts.isEmpty()) {
            return Map.of();
        }
        Map<String, String> notes = new HashMap<>();
        List<PcbaNote> rows = pcbaNoteRepository.findByPartKeys(parts);
        if (rows == null) {
            return notes;
        }
        for (PcbaNote note : rows) {
            notes.put(partKey(note.getPcbaPartNumber()), note.getPcbaNotes());
        }
        return notes;
    }

    private static Specification<NcMaster> pageSpec(String field, String query) {
        String text = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        String column = switch (field == null ? "" : field.trim()) {
            case "pcbPartNumber" -> "pcbPartNumber";
            case "pcbaPartNumber" -> "pcbaPartNumber";
            default -> "ncNumber";
        };
        return (root, criteria, cb) -> {
            if (text.isEmpty()) {
                return cb.conjunction();
            }
            Expression<String> value = cb.lower(root.get(column));
            Predicate like = cb.like(value, likePattern(text), '\\');
            if (!"ncNumber".equals(column)) {
                return like;
            }
            List<Predicate> options = new ArrayList<>();
            options.add(like);
            for (String key : ncNumberKeys(text)) {
                options.add(cb.equal(value, key));
            }
            return cb.or(options.toArray(Predicate[]::new));
        };
    }

    /** The number itself, plus the same number with or without one trailing A. */
    private static List<String> ncNumberKeys(String value) {
        List<String> keys = new ArrayList<>();
        keys.add(value);
        if (value.endsWith("a") && value.length() > 1) {
            keys.add(value.substring(0, value.length() - 1));
        } else if (!value.endsWith("a")) {
            keys.add(value + "a");
        }
        return keys;
    }

    private static String likePattern(String text) {
        return "%" + text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }

    private record NcPartRow(
            Long ncId,
            String ncNumber,
            String pcbPartNumber,
            String pcbRev,
            String pcbaPartNumber,
            String pcbaRev
    ) {
        private static NcPartRow from(Object[] row) {
            if (row == null || row.length < 6 || !(row[0] instanceof Number id)) {
                return null;
            }
            return new NcPartRow(
                    id.longValue(),
                    row[1] instanceof String number ? number : "",
                    row[2] instanceof String pcb ? pcb : null,
                    row[3] instanceof String pcbRev ? pcbRev : null,
                    row[4] instanceof String pcba ? pcba : null,
                    row[5] instanceof String pcbaRev ? pcbaRev : null);
        }
    }

    private void applyRequest(NcMaster record, NcMasterRequest request, String ncNumber) {
        String partNumber = blankToNull(request.pcbaPartNumber());
        record.setNcNumber(ncNumber);
        record.setPcbPartNumber(blankToNull(request.pcbPartNumber()));
        record.setPcbRev(blankToNull(request.pcbRev()));
        record.setPcbaPartNumber(partNumber);
        record.setPcbaRev(blankToNull(request.pcbaRev()));
        record.setNotes(blankToNull(request.notes()));
        record.setNcAlert(blankToNull(request.ncAlert()));
    }

    /**
     * A null notes argument means the form never opened the notes editor, so the
     * table is left alone. A value is written only because an NC was saved.
     */
    private String syncPcbaNotes(String partNumber, String requestedNotes) {
        if (partNumber == null) {
            return null;
        }
        var existing = pcbaNoteRepository.findByPcbaPartNumberIgnoreCase(partNumber);
        if (requestedNotes == null) {
            return existing.map(PcbaNote::getPcbaNotes).orElse(null);
        }
        String text = blankToNull(requestedNotes);
        if (existing.isEmpty()) {
            if (text == null) {
                return null;
            }
            PcbaNote created = new PcbaNote();
            created.setPcbaPartNumber(partNumber);
            created.setPcbaNotes(text);
            return pcbaNoteRepository.save(created).getPcbaNotes();
        }
        PcbaNote row = existing.get();
        row.setPcbaNotes(text);
        return pcbaNoteRepository.save(row).getPcbaNotes();
    }

    private Map<String, String> notesByPart() {
        Map<String, String> notes = new HashMap<>();
        for (PcbaNote note : pcbaNoteRepository.findAll()) {
            notes.put(partKey(note.getPcbaPartNumber()), note.getPcbaNotes());
        }
        return notes;
    }

    /**
     * Quotes linked by id, plus quotes whose stored number is this NC with or
     * without one trailing A. A quote that matches both ways is counted once.
     */
    private Map<Long, Integer> quoteCounts(List<NcMaster> records) {
        Map<Long, Integer> byId = new HashMap<>();
        Map<String, Integer> byNumber = new HashMap<>();
        Map<Long, Map<String, Integer>> overlap = new HashMap<>();
        for (Object[] row : quoteRepository.findActiveNcLinks()) {
            Long ncId = row[0] instanceof Number id ? id.longValue() : null;
            String number = row[1] instanceof String text ? text : "";
            if (ncId != null) {
                byId.merge(ncId, 1, Integer::sum);
            }
            if (!number.isEmpty()) {
                byNumber.merge(number, 1, Integer::sum);
            }
            if (ncId != null && !number.isEmpty()) {
                overlap.computeIfAbsent(ncId, ignored -> new HashMap<>()).merge(number, 1, Integer::sum);
            }
        }
        Map<Long, Integer> counts = new HashMap<>();
        for (NcMaster record : records) {
            if (record.getNcId() == null) {
                continue;
            }
            counts.put(record.getNcId(), countLinks(record.getNcId(), record.getNcNumber(), byId, byNumber, overlap));
        }
        return counts;
    }

    private static int countLinks(
            Long ncId,
            String ncNumber,
            Map<Long, Integer> byId,
            Map<String, Integer> byNumber,
            Map<Long, Map<String, Integer>> overlap
    ) {
        int total = byId.getOrDefault(ncId, 0);
        Map<String, Integer> onThisId = overlap.getOrDefault(ncId, Map.of());
        for (String key : numberKeys(ncNumber)) {
            total += byNumber.getOrDefault(key, 0);
            total -= onThisId.getOrDefault(key, 0);
        }
        return total;
    }

    private int quoteCount(NcMaster record) {
        if (record.getNcId() == null) {
            return 0;
        }
        Collection<String> keys = numberKeys(record.getNcNumber());
        if (keys.isEmpty()) {
            return (int) quoteRepository.countActiveByNcId(record.getNcId());
        }
        return (int) quoteRepository.countActiveByNcIdOrNumbers(record.getNcId(), keys);
    }

    private List<Quote> quotesFor(NcMaster record) {
        Collection<String> keys = numberKeys(record.getNcNumber());
        if (keys.isEmpty()) {
            return quoteRepository.findActiveByNcId(record.getNcId());
        }
        return quoteRepository.findActiveByNcIdOrNumbers(record.getNcId(), keys);
    }

    /** The number itself, plus the same number with one trailing A added or removed. */
    private static Set<String> numberKeys(String ncNumber) {
        String key = ncNumber == null ? "" : ncNumber.trim().toLowerCase(Locale.ROOT);
        if (key.isEmpty()) {
            return Set.of();
        }
        Set<String> keys = new HashSet<>();
        keys.add(key);
        if (key.endsWith("a") && key.length() > 1) {
            keys.add(key.substring(0, key.length() - 1));
        } else if (!key.endsWith("a")) {
            keys.add(key + "a");
        }
        return keys;
    }

    private boolean pendingRevChange(Long ncId) {
        return ncId != null && revChangeRequests.existsByNcIdAndStatus(ncId, RevChangeRequest.WAITING_APPROVAL);
    }

    private NcMasterResponse toResponse(NcMaster record, String pcbaNotes, int quoteCount, boolean pendingRevChange) {
        return new NcMasterResponse(
                record.getNcId(),
                record.getNcNumber(),
                record.getPcbPartNumber(),
                record.getPcbRev(),
                record.getPcbaPartNumber(),
                record.getPcbaRev(),
                record.getNotes(),
                record.getNcAlert(),
                pcbaNotes,
                record.getCreatedBy(),
                record.getCreatedByUserId(),
                record.getCreatedAt(),
                quoteCount,
                pendingRevChange
        );
    }

    private static String partKey(String partNumber) {
        return partNumber == null ? "" : partNumber.trim().toLowerCase(Locale.ROOT);
    }

    private static String normalizeNumber(String ncNumber) {
        return ncNumber.trim().toUpperCase(Locale.ROOT);
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private void logChanges(Long ncId, Long userId, List<FieldChange> changes) {
        List<FieldChange> diffs = changes.stream()
                .filter(change -> !sameValue(change.oldValue(), change.newValue()))
                .toList();
        if (diffs.isEmpty()) {
            return;
        }
        AppUser user = userId == null ? null : userRepository.findById(userId).orElse(null);
        String name = user == null || user.getDisplayName() == null || user.getDisplayName().isBlank()
                ? "Unknown"
                : user.getDisplayName().trim();
        Long storedUserId = user == null ? null : user.getUserId();
        LocalDateTime changedAt = LocalDateTime.now();
        List<NcMasterHistory> rows = new ArrayList<>();
        for (FieldChange change : diffs) {
            NcMasterHistory row = new NcMasterHistory();
            row.setNcId(ncId);
            row.setFieldName(change.fieldName());
            row.setOldValue(blankToNull(change.oldValue()));
            row.setNewValue(blankToNull(change.newValue()));
            row.setChangedByUserId(storedUserId);
            row.setChangedByName(name);
            row.setChangedAt(changedAt);
            rows.add(row);
        }
        historyRepository.saveAll(rows);
    }

    private static boolean sameValue(String left, String right) {
        return Objects.equals(blankToNull(left), blankToNull(right));
    }

    private record FieldChange(String fieldName, String oldValue, String newValue) {
    }
}

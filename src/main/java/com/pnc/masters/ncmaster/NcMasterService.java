package com.pnc.masters.ncmaster;

import com.pnc.masters.ncmaster.api.NcMasterNotFoundException;
import com.pnc.masters.ncmaster.api.NcMasterRequest;
import com.pnc.masters.ncmaster.api.NcMasterResponse;
import com.pnc.masters.ncmaster.api.NcPartMatchResponse;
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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
@Transactional
public class NcMasterService {

    private final NcMasterRepository ncMasterRepository;
    private final PcbaNoteRepository pcbaNoteRepository;
    private final AppUserRepository userRepository;
    private final QuoteRepository quoteRepository;
    private final RevChangeRequestRepository revChangeRequests;

    public NcMasterService(
            NcMasterRepository ncMasterRepository,
            PcbaNoteRepository pcbaNoteRepository,
            AppUserRepository userRepository,
            QuoteRepository quoteRepository,
            RevChangeRequestRepository revChangeRequests
    ) {
        this.ncMasterRepository = ncMasterRepository;
        this.pcbaNoteRepository = pcbaNoteRepository;
        this.userRepository = userRepository;
        this.quoteRepository = quoteRepository;
        this.revChangeRequests = revChangeRequests;
    }

    @Transactional(readOnly = true)
    public List<NcMasterResponse> findAll() {
        Map<String, String> notes = notesByPart();
        Map<Long, Integer> quotes = quoteCounts();
        Set<Long> pending = new HashSet<>(revChangeRequests.findNcIdsByStatus(RevChangeRequest.WAITING_APPROVAL));
        return ncMasterRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(record -> toResponse(
                        record,
                        notes.get(partKey(record.getPcbaPartNumber())),
                        quotes.getOrDefault(record.getNcId(), 0),
                        pending.contains(record.getNcId())))
                .toList();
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
        return toResponse(record, pcbaNotes, quoteCount(record.getNcId()), pendingRevChange(record.getNcId()));
    }

    @Transactional(readOnly = true)
    public List<QuoteLinkResponse> quotes(Long ncId) {
        if (!ncMasterRepository.existsById(ncId)) {
            throw new NcMasterNotFoundException(ncId);
        }
        return quoteRepository.findActiveByNcId(ncId).stream()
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
        List<NcMaster> records = ncMasterRepository.findAllByOrderByCreatedAtDesc();
        if (records == null || records.isEmpty()) {
            return List.of();
        }
        Set<Long> pending = new HashSet<>(revChangeRequests.findNcIdsByStatus(RevChangeRequest.WAITING_APPROVAL));
        return records.stream()
                .filter(record -> excludeNcId == null || !excludeNcId.equals(record.getNcId()))
                .map(record -> match(record, pcb ? record.getPcbPartNumber() : record.getPcbaPartNumber(),
                        pcb ? record.getPcbRev() : record.getPcbaRev(), partNumber, pending.contains(record.getNcId())))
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
        return toResponse(saved, pcbaNotes, 0, false);
    }

    public NcMasterResponse update(Long id, NcMasterRequest request) {
        NcMaster record = ncMasterRepository.findById(id).orElseThrow(() -> new NcMasterNotFoundException(id));
        boolean pendingRequest = pendingRevChange(record.getNcId());
        String ncNumber = pendingRequest ? record.getNcNumber() : normalizeNumber(request.ncNumber());
        if (!pendingRequest && ncMasterRepository.existsByNcNumberIgnoreCaseAndNcIdNot(ncNumber, id)) {
            throw new NcNumberExistsException(ncNumber);
        }
        boolean usedOnQuote = quoteCount(record.getNcId()) > 0;
        String pcbPartNumber = record.getPcbPartNumber();
        String pcbRev = record.getPcbRev();
        String pcbaPartNumber = record.getPcbaPartNumber();
        String pcbaRev = record.getPcbaRev();
        applyRequest(record, request, ncNumber);
        if (usedOnQuote || pendingRequest) {
            record.setPcbPartNumber(pcbPartNumber);
            record.setPcbRev(pcbRev);
            record.setPcbaPartNumber(pcbaPartNumber);
            record.setPcbaRev(pcbaRev);
        }
        NcMaster saved = ncMasterRepository.save(record);
        String pcbaNotes = syncPcbaNotes(saved.getPcbaPartNumber(), request.pcbaNotes());
        return toResponse(saved, pcbaNotes, quoteCount(saved.getNcId()), pendingRevChange(saved.getNcId()));
    }

    private static NcPartMatchResponse match(NcMaster record, String partNumber, String rev, String query, boolean pendingRevChange) {
        if (partNumber == null || partNumber.isBlank()) {
            return null;
        }
        return new NcPartMatchResponse(
                record.getNcId(),
                record.getNcNumber(),
                partNumber,
                rev,
                PartNumberSimilarity.percent(query, partNumber),
                pendingRevChange);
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

    private Map<Long, Integer> quoteCounts() {
        Map<Long, Integer> counts = new HashMap<>();
        for (Object[] row : quoteRepository.countByNcId()) {
            if (row[0] instanceof Number id && row[1] instanceof Number count) {
                counts.put(id.longValue(), count.intValue());
            }
        }
        return counts;
    }

    private int quoteCount(Long ncId) {
        if (ncId == null) {
            return 0;
        }
        return (int) quoteRepository.countActiveByNcId(ncId);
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
}

package com.pnc.masters.ncmaster;

import com.pnc.masters.ncmaster.api.NcMasterHistoryResponse;
import com.pnc.masters.ncmaster.api.NcMasterPageResponse;
import com.pnc.masters.ncmaster.api.NcMasterRequest;
import com.pnc.masters.ncmaster.api.NcMasterResponse;
import com.pnc.masters.ncmaster.api.NcPartMatchResponse;
import com.pnc.masters.quote.api.QuoteLinkResponse;
import com.pnc.masters.ncmaster.api.NcNumberAvailabilityResponse;
import com.pnc.masters.ncmaster.api.PcbaNoteLookupResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/v1/nc-masters")
public class NcMasterController {

    private final NcMasterService ncMasterService;

    public NcMasterController(NcMasterService ncMasterService) {
        this.ncMasterService = ncMasterService;
    }

    @GetMapping
    public Object findAll(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String field,
            @RequestParam(required = false) String q
    ) {
        if (page == null && (q == null || q.isBlank())) {
            return ncMasterService.findAll();
        }
        return ncMasterService.page(page == null ? 0 : page, size, field, q);
    }

    @GetMapping("/by-number")
    public NcMasterResponse findByNumber(@RequestParam String ncNumber) {
        return ncMasterService.findByNumber(ncNumber);
    }

    @GetMapping("/exists")
    public NcNumberAvailabilityResponse exists(
            @RequestParam String ncNumber,
            @RequestParam(required = false) Long excludeNcId
    ) {
        return ncMasterService.checkNcNumber(ncNumber, excludeNcId);
    }

    @GetMapping("/pcba-notes")
    public PcbaNoteLookupResponse pcbaNotes(@RequestParam String partNumber) {
        return ncMasterService.lookupPcbaNote(partNumber);
    }

    @GetMapping("/similar")
    public List<NcPartMatchResponse> similar(
            @RequestParam String field,
            @RequestParam String partNumber,
            @RequestParam(required = false) Long excludeNcId
    ) {
        return ncMasterService.similar(field, partNumber, excludeNcId);
    }

    @PostMapping
    public ResponseEntity<NcMasterResponse> create(
            @Valid @RequestBody NcMasterRequest request,
            Authentication authentication
    ) {
        Long userId = (Long) authentication.getPrincipal();
        NcMasterResponse response = ncMasterService.create(request, userId);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(response.ncId()).toUri();
        return ResponseEntity.created(location).body(response);
    }

    @GetMapping("/{id}/quotes")
    public List<QuoteLinkResponse> quotes(@PathVariable Long id) {
        return ncMasterService.quotes(id);
    }

    @GetMapping("/{id}/history")
    public List<NcMasterHistoryResponse> history(@PathVariable Long id) {
        return ncMasterService.history(id);
    }

    @PutMapping("/{id}")
    public NcMasterResponse update(
            @PathVariable Long id,
            @Valid @RequestBody NcMasterRequest request,
            Authentication authentication
    ) {
        Long userId = (Long) authentication.getPrincipal();
        return ncMasterService.update(id, request, userId);
    }
}

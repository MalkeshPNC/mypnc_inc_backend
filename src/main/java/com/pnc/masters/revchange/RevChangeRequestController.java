package com.pnc.masters.revchange;

import com.pnc.masters.revchange.api.RevChangeCreatedNcRequest;
import com.pnc.masters.revchange.api.RevChangeDecisionRequest;
import com.pnc.masters.revchange.api.RevChangeRequestCreate;
import com.pnc.masters.revchange.api.RevChangeRequestResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/v1/nc-rev-change-requests")
public class RevChangeRequestController {

    private final RevChangeRequestService requests;

    public RevChangeRequestController(RevChangeRequestService requests) {
        this.requests = requests;
    }

    @GetMapping("/by-task/{taskId}")
    public RevChangeRequestResponse byTask(@PathVariable Long taskId, Authentication authentication) {
        return requests.byTask(taskId, userId(authentication));
    }

    @GetMapping("/by-nc/{ncId}")
    public RevChangeRequestResponse byNc(@PathVariable Long ncId) {
        return requests.openForNc(ncId);
    }

    @PostMapping("/{id}/decision")
    public RevChangeRequestResponse decide(@PathVariable Long id,
                                           @RequestBody RevChangeDecisionRequest request,
                                           Authentication authentication) {
        return requests.decide(id, userId(authentication), request);
    }

    @GetMapping
    public List<RevChangeRequestResponse> list(Authentication authentication) {
        return requests.list(userId(authentication));
    }

    @GetMapping("/history")
    public List<RevChangeRequestResponse> history() {
        return requests.history();
    }

    @PostMapping
    public ResponseEntity<RevChangeRequestResponse> create(@RequestBody RevChangeRequestCreate request,
                                                           Authentication authentication) {
        RevChangeRequestResponse response = requests.create(userId(authentication), request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(response.requestId()).toUri();
        return ResponseEntity.created(location).body(response);
    }

    @PostMapping("/{id}/created-nc")
    public RevChangeRequestResponse attachCreatedNc(@PathVariable Long id,
                                                     @RequestBody RevChangeCreatedNcRequest request,
                                                     Authentication authentication) {
        return requests.attachCreatedNc(id, userId(authentication), request);
    }

    private static Long userId(Authentication authentication) {
        return (Long) authentication.getPrincipal();
    }
}

package com.inventory.inventory.api;

import com.inventory.identity.domain.InventoryPrincipal;
import com.inventory.inventory.domain.DocumentStatus;
import com.inventory.inventory.dto.IssueRequest;
import com.inventory.inventory.dto.IssueResponse;
import com.inventory.inventory.service.IssueService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/inventory/issues")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
public class IssueController {
    private final IssueService issueService;

    public IssueController(IssueService issueService) {
        this.issueService = issueService;
    }

    @GetMapping
    public List<IssueResponse> list(@RequestParam(required = false) DocumentStatus status) {
        return issueService.list(status);
    }

    @GetMapping("/{issueId}")
    public IssueResponse get(@PathVariable UUID issueId) {
        return issueService.get(issueId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public IssueResponse createDraft(@Valid @RequestBody IssueRequest request,
                                     @AuthenticationPrincipal InventoryPrincipal actor) {
        return issueService.createDraft(request, actor);
    }

    @PutMapping("/{issueId}")
    public IssueResponse updateDraft(@PathVariable UUID issueId, @Valid @RequestBody IssueRequest request,
                                     @AuthenticationPrincipal InventoryPrincipal actor) {
        return issueService.updateDraft(issueId, request, actor);
    }

    @DeleteMapping("/{issueId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteDraft(@PathVariable UUID issueId, @AuthenticationPrincipal InventoryPrincipal actor) {
        issueService.deleteDraft(issueId, actor);
    }

    @PostMapping("/{issueId}/post")
    public IssueResponse post(@PathVariable UUID issueId, @AuthenticationPrincipal InventoryPrincipal actor) {
        return issueService.post(issueId, actor);
    }

    @PostMapping("/quick")
    @ResponseStatus(HttpStatus.CREATED)
    public IssueResponse quickPost(@Valid @RequestBody IssueRequest request,
                                   @AuthenticationPrincipal InventoryPrincipal actor) {
        return issueService.quickPost(request, actor);
    }
}

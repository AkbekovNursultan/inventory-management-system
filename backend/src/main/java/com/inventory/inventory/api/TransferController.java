package com.inventory.inventory.api;

import com.inventory.identity.domain.InventoryPrincipal;
import com.inventory.inventory.domain.DocumentStatus;
import com.inventory.inventory.dto.TransferRequest;
import com.inventory.inventory.dto.TransferResponse;
import com.inventory.inventory.service.TransferService;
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
@RequestMapping("/api/v1/inventory/transfers")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
public class TransferController {
    private final TransferService transferService;

    public TransferController(TransferService transferService) {
        this.transferService = transferService;
    }

    @GetMapping
    public List<TransferResponse> list(@RequestParam(required = false) DocumentStatus status) {
        return transferService.list(status);
    }

    @GetMapping("/{transferId}")
    public TransferResponse get(@PathVariable UUID transferId) {
        return transferService.get(transferId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TransferResponse createDraft(@Valid @RequestBody TransferRequest request,
                                        @AuthenticationPrincipal InventoryPrincipal actor) {
        return transferService.createDraft(request, actor);
    }

    @PutMapping("/{transferId}")
    public TransferResponse updateDraft(@PathVariable UUID transferId, @Valid @RequestBody TransferRequest request,
                                        @AuthenticationPrincipal InventoryPrincipal actor) {
        return transferService.updateDraft(transferId, request, actor);
    }

    @DeleteMapping("/{transferId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteDraft(@PathVariable UUID transferId,
                            @AuthenticationPrincipal InventoryPrincipal actor) {
        transferService.deleteDraft(transferId, actor);
    }

    @PostMapping("/{transferId}/post")
    public TransferResponse post(@PathVariable UUID transferId,
                                 @AuthenticationPrincipal InventoryPrincipal actor) {
        return transferService.post(transferId, actor);
    }
}

package com.inventory.inventory.api;

import com.inventory.identity.domain.InventoryPrincipal;
import com.inventory.inventory.domain.DocumentStatus;
import com.inventory.inventory.dto.ReceiptRequest;
import com.inventory.inventory.dto.ReceiptResponse;
import com.inventory.inventory.service.ReceiptService;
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
@RequestMapping("/api/v1/inventory/receipts")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
public class ReceiptController {
    private final ReceiptService receiptService;

    public ReceiptController(ReceiptService receiptService) {
        this.receiptService = receiptService;
    }

    @GetMapping
    public List<ReceiptResponse> list(@RequestParam(required = false) DocumentStatus status) {
        return receiptService.list(status);
    }

    @GetMapping("/{receiptId}")
    public ReceiptResponse get(@PathVariable UUID receiptId) {
        return receiptService.get(receiptId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ReceiptResponse createDraft(@Valid @RequestBody ReceiptRequest request, @AuthenticationPrincipal InventoryPrincipal actor) {
        return receiptService.createDraft(request, actor);
    }

    @PutMapping("/{receiptId}")
    public ReceiptResponse updateDraft(@PathVariable UUID receiptId, @Valid @RequestBody ReceiptRequest request,
                                       @AuthenticationPrincipal InventoryPrincipal actor) {
        return receiptService.updateDraft(receiptId, request, actor);
    }

    @DeleteMapping("/{receiptId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteDraft(@PathVariable UUID receiptId, @AuthenticationPrincipal InventoryPrincipal actor) {
        receiptService.deleteDraft(receiptId, actor);
    }

    @PostMapping("/{receiptId}/post")
    public ReceiptResponse post(@PathVariable UUID receiptId, @AuthenticationPrincipal InventoryPrincipal actor) {
        return receiptService.post(receiptId, actor);
    }
}

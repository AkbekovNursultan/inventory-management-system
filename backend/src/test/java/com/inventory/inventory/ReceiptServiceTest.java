package com.inventory.inventory;

import com.inventory.audit.service.AuditService;
import com.inventory.catalog.repository.ProductPackagingRepository;
import com.inventory.catalog.repository.ProductRepository;
import com.inventory.identity.domain.InventoryPrincipal;
import com.inventory.identity.domain.UserRole;
import com.inventory.identity.entity.UserAccount;
import com.inventory.identity.repository.UserAccountRepository;
import com.inventory.inventory.domain.DocumentType;
import com.inventory.inventory.entity.StockDocument;
import com.inventory.inventory.repository.StockBalanceRepository;
import com.inventory.inventory.repository.StockDocumentLineRepository;
import com.inventory.inventory.repository.StockDocumentRepository;
import com.inventory.inventory.service.ReceiptService;
import com.inventory.locations.entity.StorageLocation;
import com.inventory.locations.repository.StorageLocationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReceiptServiceTest {
    @Mock StockDocumentRepository documents;
    @Mock StockDocumentLineRepository documentLines;
    @Mock StockBalanceRepository balances;
    @Mock ProductRepository products;
    @Mock ProductPackagingRepository packagings;
    @Mock StorageLocationRepository locations;
    @Mock UserAccountRepository users;
    @Mock AuditService auditService;
    @InjectMocks ReceiptService service;

    @Test
    void anotherManagerIsStoppedBeforeAnyStockIsTouched() {
        var document = draft();
        when(documents.findForUpdate(document.getId())).thenReturn(Optional.of(document));
        var other = new InventoryPrincipal(UUID.randomUUID(), "other", "hash", UserRole.MANAGER, true);

        assertThatThrownBy(() -> service.post(document.getId(), other))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("403");
        verifyNoInteractions(balances, auditService);
    }

    @Test
    void aPostedDocumentIsRefusedBeforeAnyStockIsTouched() {
        var document = draft();
        document.markPosted(document.getCreatedBy(), OffsetDateTime.now());
        when(documents.findForUpdate(document.getId())).thenReturn(Optional.of(document));
        var admin = new InventoryPrincipal(UUID.randomUUID(), "root", "hash", UserRole.ADMIN, true);

        assertThatThrownBy(() -> service.post(document.getId(), admin))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("409");
        verifyNoInteractions(balances, auditService);
    }

    private StockDocument draft() {
        var creator = new UserAccount("creator", "hash", UserRole.MANAGER);
        return new StockDocument(DocumentType.RECEIPT, null, new StorageLocation("Main"), creator, null);
    }
}

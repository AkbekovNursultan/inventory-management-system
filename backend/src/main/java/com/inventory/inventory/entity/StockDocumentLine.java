package com.inventory.inventory.entity;

import com.inventory.common.domain.DomainRuleException;
import com.inventory.catalog.entity.Product;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "stock_document_line")
public class StockDocumentLine {
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "document_id", nullable = false)
    private StockDocument document;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Column(nullable = false, precision = 14, scale = 3)
    private BigDecimal quantity;

    protected StockDocumentLine() {
    }

    public StockDocumentLine(StockDocument document, Product product, BigDecimal quantity) {
        if (quantity == null || quantity.signum() == 0 || quantity.scale() > 3) {
            throw new DomainRuleException("Quantity must be non-zero with at most three decimal places");
        }
        if (!document.isReversal()) product.ensureAvailableForNewDocuments();
        product.validateQuantity(quantity.abs());
        this.id = UUID.randomUUID();
        this.document = document;
        this.product = product;
        this.quantity = quantity;
    }

    public UUID getId() { return id; }
    public StockDocument getDocument() { return document; }
    public Product getProduct() { return product; }
    public BigDecimal getQuantity() { return quantity; }
}

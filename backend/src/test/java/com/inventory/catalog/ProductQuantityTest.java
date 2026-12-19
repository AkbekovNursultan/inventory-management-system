package com.inventory.catalog;

import com.inventory.catalog.domain.ProductUnit;
import com.inventory.catalog.entity.Product;
import com.inventory.common.domain.DomainRuleException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProductQuantityTest {

    @ParameterizedTest
    @CsvSource({"PIECE,0", "PIECE,5.000", "METRE,0.001", "METRE,99999999999.999"})
    void acceptsValidQuantities(ProductUnit unit, BigDecimal quantity) {
        assertThatCode(() -> product(unit).validateQuantity(quantity)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "0.0001", "100000000000"})
    void rejectsNegativeTooPreciseAndTooLargeQuantities(String quantity) {
        assertThatThrownBy(() -> product(ProductUnit.METRE).validateQuantity(new BigDecimal(quantity)))
                .isInstanceOf(DomainRuleException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.5", "2.001"})
    void rejectsFractionalPieces(String quantity) {
        assertThatThrownBy(() -> product(ProductUnit.PIECE).validateQuantity(new BigDecimal(quantity)))
                .isInstanceOf(DomainRuleException.class)
                .hasMessage("PIECE quantities must be whole numbers");
    }

    private Product product(ProductUnit unit) {
        return new Product("SKU", "Name", "Category", unit, "", BigDecimal.ZERO);
    }
}

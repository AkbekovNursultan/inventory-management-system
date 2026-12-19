package com.inventory.common.domain;

/** A business rule was broken. The message is safe to show to API clients. */
public class DomainRuleException extends IllegalArgumentException {
    public DomainRuleException(String message) {
        super(message);
    }
}

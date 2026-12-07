package br.com.aurora.labs.immutability;

import java.math.BigDecimal;

/** One line of a repair estimate: the part and what it costs. */
public record Item(String part, BigDecimal amount) {}

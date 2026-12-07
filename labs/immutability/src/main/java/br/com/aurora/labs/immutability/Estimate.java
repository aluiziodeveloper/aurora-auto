package br.com.aurora.labs.immutability;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/** A repair estimate: the items a shop sends, in order. */
public record Estimate(List<Item> items) {

    /** A copy, not the list given: whoever made that list can still change it. The copy also refuses changes. */
    public Estimate {
        items = List.copyOf(items);
    }

    public BigDecimal total() {
        return items.stream().map(Item::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Nothing changes here: the new item goes into a new estimate. */
    public Estimate withItem(Item item) {
        return new Estimate(Stream.concat(items.stream(), Stream.of(item)).toList());
    }

    /** The item of a part, or nothing: an absent part is an answer, not an error and not a null. */
    public Optional<Item> itemFor(String part) {
        return items.stream().filter(item -> item.part().equals(part)).findFirst();
    }
}

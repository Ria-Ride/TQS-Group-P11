package pt.ua.deti.tqs.p11.application;

import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * One page of a longer list, as a port returns it: the items of the page, which page it is (counted
 * from 0), the page size asked for, and how many items there are in all. Free of Spring types, so
 * the application layer does not depend on Spring Data (ArchUnit).
 *
 * @param items the items of this page; empty for a page past the end
 */
public record ResultPage<T>(List<T> items, int page, int size, long totalItems) {

  public ResultPage {
    items = List.copyOf(Objects.requireNonNull(items, "items"));
    if (page < 0 || size < 1 || totalItems < 0) {
      throw new IllegalArgumentException(
          "Invalid page %d of size %d with %d items".formatted(page, size, totalItems));
    }
  }

  /** How many pages the whole list takes; 0 when it is empty. */
  public int totalPages() {
    return Math.toIntExact(Math.ceilDiv(totalItems, size));
  }

  /** The same page, with each item changed by the function. */
  public <R> ResultPage<R> map(Function<? super T, ? extends R> function) {
    Objects.requireNonNull(function, "function");
    List<R> mapped = items.stream().<R>map(function).toList();
    return new ResultPage<>(mapped, page, size, totalItems);
  }
}

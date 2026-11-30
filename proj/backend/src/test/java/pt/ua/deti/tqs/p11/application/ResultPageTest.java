package pt.ua.deti.tqs.p11.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** One page of a longer list (US07): which page, its size and how many items there are in all. */
class ResultPageTest {

  @ParameterizedTest(name = "{0} items in pages of {1}: {2} pages")
  @CsvSource({"0, 10, 0", "1, 10, 1", "10, 10, 1", "11, 10, 2", "25, 10, 3"})
  void totalPages_roundsUp(long totalItems, int size, int pages) {
    assertThat(new ResultPage<>(List.of(), 0, size, totalItems).totalPages()).isEqualTo(pages);
  }

  @Test
  void new_withAnInvalidPageSizeOrTotal_isRefused() {
    List<String> none = List.of();

    assertThatThrownBy(() -> new ResultPage<>(none, -1, 10, 0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new ResultPage<>(none, 0, 0, 0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new ResultPage<>(none, 0, 10, -1))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void map_keepsThePageAndChangesTheItems() {
    ResultPage<String> words = new ResultPage<>(List.of("a", "bcd"), 1, 2, 5);

    ResultPage<Integer> lengths = words.map(String::length);

    assertThat(lengths).isEqualTo(new ResultPage<>(List.of(1, 3), 1, 2, 5));
  }
}

package pt.ua.deti.tqs.p11.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotWritableException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.context.request.async.AsyncRequestTimeoutException;

/**
 * KAN-734: Spring MVC errors that ApiErrorsApiIT does not reach over HTTP get the generic detail of
 * their status, never Spring's own message. The cases it covers (400, 404, 405, 415) are not
 * repeated here.
 */
class ApiExceptionHandlerTest {

  private final ApiExceptionHandler handler = new ApiExceptionHandler();
  private final WebRequest request =
      new ServletWebRequest(new MockHttpServletRequest(), new MockHttpServletResponse());

  static Stream<Arguments> errorsWithTheGenericDetailOfTheirStatus() {
    return Stream.of(
        arguments(
            new HttpMediaTypeNotAcceptableException(List.of(MediaType.APPLICATION_JSON)),
            HttpStatus.NOT_ACCEPTABLE,
            "The resource cannot be returned in an accepted format"),
        arguments(
            new MissingServletRequestParameterException("plannedEnd", "Instant"),
            HttpStatus.BAD_REQUEST,
            "The request is not valid"),
        arguments(
            new HttpMessageNotWritableException(
                "Could not write JSON: java.lang.IllegalStateException: no serializer"),
            HttpStatus.INTERNAL_SERVER_ERROR,
            "The server could not complete the request"),
        arguments(
            new AsyncRequestTimeoutException(),
            HttpStatus.SERVICE_UNAVAILABLE,
            "The server could not complete the request"));
  }

  @ParameterizedTest(name = "{1}")
  @MethodSource("errorsWithTheGenericDetailOfTheirStatus")
  void springMvcError_getsTheGenericDetailOfItsStatusAndNoFieldErrors(
      Exception error, HttpStatus status, String detail) throws Exception {
    ResponseEntity<Object> response = handler.handleException(error, request);

    assertThat(response).isNotNull();
    assertThat(response.getStatusCode()).isEqualTo(status);
    assertThat(response.getBody())
        .isInstanceOfSatisfying(
            ProblemDetail.class,
            problem -> {
              assertThat(problem.getStatus()).isEqualTo(status.value());
              assertThat(problem.getDetail()).isEqualTo(detail);
              assertThat(problem.getProperties()).containsEntry("errors", Map.of());
            });
  }
}

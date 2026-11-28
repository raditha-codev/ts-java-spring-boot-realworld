package io.spring.api.exception;

import static org.mockito.Mockito.mock;

import java.util.Map;
import java.util.Set;
import javax.validation.ConstraintViolation;
import javax.validation.ConstraintViolationException;
import javax.validation.Validation;
import javax.validation.constraints.NotBlank;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.context.request.WebRequest;

public class CustomizeExceptionHandlerTest {
  private final CustomizeExceptionHandler handler = new CustomizeExceptionHandler();
  private final WebRequest request = mock(WebRequest.class);

  static class Sample {
    @NotBlank(message = "can't be empty")
    String title;
  }

  private BeanPropertyBindingResult bindingResult() {
    BeanPropertyBindingResult result = new BeanPropertyBindingResult(new Object(), "param");
    result.addError(
        new FieldError(
            "param", "email", null, false, new String[] {"NotBlank"}, null, "can't be empty"));
    return result;
  }

  private void assertSingleEmailError(ErrorResource body) {
    Assertions.assertEquals(1, body.getFieldErrors().size());
    FieldErrorResource error = body.getFieldErrors().get(0);
    Assertions.assertEquals("param", error.getResource());
    Assertions.assertEquals("email", error.getField());
    Assertions.assertEquals("NotBlank", error.getCode());
    Assertions.assertEquals("can't be empty", error.getMessage());
  }

  @Test
  public void should_return_422_with_field_errors_for_invalid_request() {
    ResponseEntity<Object> response =
        handler.handleInvalidRequest(new InvalidRequestException(bindingResult()), request);

    Assertions.assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, response.getStatusCode());
    Assertions.assertEquals(MediaType.APPLICATION_JSON, response.getHeaders().getContentType());
    assertSingleEmailError((ErrorResource) response.getBody());
  }

  @Test
  public void should_return_422_with_message_for_invalid_authentication() {
    ResponseEntity<Object> response =
        handler.handleInvalidAuthentication(new InvalidAuthenticationException(), request);

    Assertions.assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, response.getStatusCode());
    Assertions.assertEquals(
        "invalid email or password", ((Map<?, ?>) response.getBody()).get("message"));
  }

  @Test
  public void should_return_422_with_field_errors_for_invalid_method_argument() {
    ResponseEntity<Object> response =
        handler.handleMethodArgumentNotValid(
            new MethodArgumentNotValidException(null, bindingResult()),
            new HttpHeaders(),
            HttpStatus.BAD_REQUEST,
            request);

    Assertions.assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, response.getStatusCode());
    assertSingleEmailError((ErrorResource) response.getBody());
  }

  @Test
  public void should_map_constraint_violations_to_field_errors() {
    Set<ConstraintViolation<Sample>> violations =
        Validation.buildDefaultValidatorFactory().getValidator().validate(new Sample());

    ErrorResource body =
        handler.handleConstraintViolation(new ConstraintViolationException(violations), request);

    Assertions.assertEquals(1, body.getFieldErrors().size());
    FieldErrorResource error = body.getFieldErrors().get(0);
    Assertions.assertEquals(Sample.class.getName(), error.getResource());
    Assertions.assertEquals("title", error.getField());
    Assertions.assertEquals("NotBlank", error.getCode());
    Assertions.assertEquals("can't be empty", error.getMessage());
  }
}

package io.spring.graphql.exception;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import graphql.GraphQLError;
import graphql.execution.DataFetcherExceptionHandlerParameters;
import graphql.execution.DataFetcherExceptionHandlerResult;
import graphql.execution.ResultPath;
import io.spring.api.exception.InvalidAuthenticationException;
import io.spring.graphql.types.Error;
import java.util.List;
import java.util.Set;
import javax.validation.ConstraintViolation;
import javax.validation.ConstraintViolationException;
import javax.validation.Validation;
import javax.validation.constraints.Email;
import javax.validation.constraints.NotBlank;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class GraphQLCustomizeExceptionHandlerTest {
  private final GraphQLCustomizeExceptionHandler handler = new GraphQLCustomizeExceptionHandler();

  static class Sample {
    @NotBlank(message = "can't be empty")
    String username;

    @Email(message = "should be an email")
    @NotBlank(message = "can't be empty")
    String email = "not-an-email";
  }

  private ConstraintViolationException violations() {
    Set<ConstraintViolation<Sample>> set =
        Validation.buildDefaultValidatorFactory().getValidator().validate(new Sample());
    return new ConstraintViolationException("invalid", set);
  }

  private DataFetcherExceptionHandlerParameters params(Throwable exception) {
    DataFetcherExceptionHandlerParameters params =
        mock(DataFetcherExceptionHandlerParameters.class);
    when(params.getException()).thenReturn(exception);
    when(params.getPath()).thenReturn(ResultPath.rootPath().segment("createUser"));
    return params;
  }

  @Test
  public void should_map_invalid_authentication_to_unauthenticated_error() {
    DataFetcherExceptionHandlerResult result =
        handler.onException(params(new InvalidAuthenticationException()));

    Assertions.assertEquals(1, result.getErrors().size());
    GraphQLError error = result.getErrors().get(0);
    Assertions.assertEquals("invalid email or password", error.getMessage());
    Assertions.assertEquals("UNAUTHENTICATED", error.getExtensions().get("errorType"));
    Assertions.assertEquals(List.of("createUser"), error.getPath());
  }

  @Test
  public void should_map_constraint_violation_to_bad_request_with_field_errors() {
    DataFetcherExceptionHandlerResult result = handler.onException(params(violations()));

    Assertions.assertEquals(1, result.getErrors().size());
    GraphQLError error = result.getErrors().get(0);
    Assertions.assertEquals("BAD_REQUEST", error.getExtensions().get("errorType"));
    Assertions.assertEquals(List.of("can't be empty"), error.getExtensions().get("username"));
    Assertions.assertEquals(List.of("should be an email"), error.getExtensions().get("email"));
  }

  @Test
  public void should_delegate_other_exceptions_to_default_handler() {
    DataFetcherExceptionHandlerResult result =
        handler.onException(params(new IllegalStateException("boom")));

    Assertions.assertEquals(1, result.getErrors().size());
    Assertions.assertTrue(result.getErrors().get(0).getMessage().contains("boom"));
  }

  @Test
  public void should_group_violation_messages_by_field_as_data() {
    Error error = GraphQLCustomizeExceptionHandler.getErrorsAsData(violations());

    Assertions.assertEquals("BAD_REQUEST", error.getMessage());
    Assertions.assertEquals(2, error.getErrors().size());
    Assertions.assertTrue(
        error.getErrors().stream()
            .anyMatch(
                e -> e.getKey().equals("email") && e.getValue().contains("should be an email")));
    Assertions.assertTrue(
        error.getErrors().stream()
            .anyMatch(
                e -> e.getKey().equals("username") && e.getValue().contains("can't be empty")));
  }
}

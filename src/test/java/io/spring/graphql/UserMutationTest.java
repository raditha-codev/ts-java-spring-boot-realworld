package io.spring.graphql;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import graphql.execution.DataFetcherResult;
import io.spring.api.exception.InvalidAuthenticationException;
import io.spring.application.user.RegisterParam;
import io.spring.application.user.UpdateUserCommand;
import io.spring.application.user.UserService;
import io.spring.core.user.User;
import io.spring.core.user.UserRepository;
import io.spring.graphql.types.CreateUserInput;
import io.spring.graphql.types.Error;
import io.spring.graphql.types.UpdateUserInput;
import io.spring.graphql.types.UserPayload;
import io.spring.graphql.types.UserResult;
import java.util.Optional;
import java.util.Set;
import javax.validation.ConstraintViolation;
import javax.validation.ConstraintViolationException;
import javax.validation.Validation;
import javax.validation.constraints.NotBlank;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.security.crypto.password.PasswordEncoder;

public class UserMutationTest {
  private UserRepository userRepository;
  private PasswordEncoder passwordEncoder;
  private UserService userService;
  private UserMutation userMutation;
  private User user;

  static class Sample {
    @NotBlank(message = "can't be empty")
    String email;
  }

  @BeforeEach
  public void setUp() {
    userRepository = Mockito.mock(UserRepository.class);
    passwordEncoder = Mockito.mock(PasswordEncoder.class);
    userService = Mockito.mock(UserService.class);
    userMutation = new UserMutation(userRepository, passwordEncoder, userService);
    user = new User("john@jacob.com", "johnjacob", "encoded", "", "");
  }

  @AfterEach
  public void tearDown() {
    GraphQLTestSupport.clear();
  }

  @Test
  public void should_create_user() {
    when(userService.createUser(any())).thenReturn(user);
    CreateUserInput input =
        CreateUserInput.newBuilder()
            .email("john@jacob.com")
            .username("johnjacob")
            .password("123")
            .build();

    DataFetcherResult<UserResult> result = userMutation.createUser(input);

    ArgumentCaptor<RegisterParam> param = ArgumentCaptor.forClass(RegisterParam.class);
    verify(userService).createUser(param.capture());
    Assertions.assertEquals("john@jacob.com", param.getValue().getEmail());
    Assertions.assertEquals("johnjacob", param.getValue().getUsername());
    Assertions.assertTrue(result.getData() instanceof UserPayload);
    Assertions.assertSame(user, result.getLocalContext());
  }

  @Test
  public void should_return_errors_as_data_when_create_user_invalid() {
    Set<ConstraintViolation<Sample>> violations =
        Validation.buildDefaultValidatorFactory().getValidator().validate(new Sample());
    when(userService.createUser(any())).thenThrow(new ConstraintViolationException(violations));

    DataFetcherResult<UserResult> result =
        userMutation.createUser(CreateUserInput.newBuilder().email("").build());

    Assertions.assertTrue(result.getData() instanceof Error);
    Error error = (Error) result.getData();
    Assertions.assertEquals("BAD_REQUEST", error.getMessage());
    Assertions.assertEquals(1, error.getErrors().size());
    Assertions.assertEquals("email", error.getErrors().get(0).getKey());
    Assertions.assertEquals("can't be empty", error.getErrors().get(0).getValue().get(0));
    Assertions.assertNull(result.getLocalContext());
  }

  @Test
  public void should_login_with_correct_password() {
    when(userRepository.findByEmail(eq(user.getEmail()))).thenReturn(Optional.of(user));
    when(passwordEncoder.matches(eq("123"), eq("encoded"))).thenReturn(true);

    DataFetcherResult<UserPayload> result = userMutation.login("123", user.getEmail());

    Assertions.assertSame(user, result.getLocalContext());
  }

  @Test
  public void should_reject_login_with_wrong_password() {
    when(userRepository.findByEmail(eq(user.getEmail()))).thenReturn(Optional.of(user));
    when(passwordEncoder.matches(eq("wrong"), eq("encoded"))).thenReturn(false);

    Assertions.assertThrows(
        InvalidAuthenticationException.class, () -> userMutation.login("wrong", user.getEmail()));
  }

  @Test
  public void should_reject_login_with_unknown_email() {
    when(userRepository.findByEmail(eq("unknown@b.com"))).thenReturn(Optional.empty());

    Assertions.assertThrows(
        InvalidAuthenticationException.class, () -> userMutation.login("123", "unknown@b.com"));
  }

  @Test
  public void should_update_current_user() {
    GraphQLTestSupport.login(user);
    UpdateUserInput input =
        UpdateUserInput.newBuilder()
            .username("newname")
            .email("new@b.com")
            .bio("bio")
            .password("pass")
            .image("img")
            .build();

    DataFetcherResult<UserPayload> result = userMutation.updateUser(input);

    ArgumentCaptor<UpdateUserCommand> command = ArgumentCaptor.forClass(UpdateUserCommand.class);
    verify(userService).updateUser(command.capture());
    Assertions.assertSame(user, command.getValue().getTargetUser());
    Assertions.assertEquals("newname", command.getValue().getParam().getUsername());
    Assertions.assertEquals("new@b.com", command.getValue().getParam().getEmail());
    Assertions.assertEquals("bio", command.getValue().getParam().getBio());
    Assertions.assertEquals("pass", command.getValue().getParam().getPassword());
    Assertions.assertEquals("img", command.getValue().getParam().getImage());
    Assertions.assertSame(user, result.getLocalContext());
  }

  @Test
  public void should_return_null_when_anonymous_updates_user() {
    GraphQLTestSupport.anonymous();

    Assertions.assertNull(userMutation.updateUser(UpdateUserInput.newBuilder().build()));
    verify(userService, never()).updateUser(any());
  }
}

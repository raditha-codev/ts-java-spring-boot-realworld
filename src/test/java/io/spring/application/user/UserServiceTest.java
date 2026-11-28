package io.spring.application.user;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.spring.core.user.User;
import io.spring.core.user.UserRepository;
import java.util.Optional;
import javax.validation.ConstraintValidatorContext;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.security.crypto.password.PasswordEncoder;

public class UserServiceTest {
  @Mock private UserRepository userRepository;

  @Mock private PasswordEncoder passwordEncoder;

  @InjectMocks private UpdateUserValidator updateUserValidator;

  @InjectMocks private DuplicatedEmailValidator duplicatedEmailValidator;

  @InjectMocks private DuplicatedUsernameValidator duplicatedUsernameValidator;

  private ConstraintValidatorContext context;

  private UserService userService;

  private User user;

  @BeforeEach
  public void setUp() throws Exception {
    MockitoAnnotations.openMocks(this);
    context = mock(ConstraintValidatorContext.class, Answers.RETURNS_DEEP_STUBS);
    userService = new UserService(userRepository, "default-image", passwordEncoder);
    user = new User("john@jacob.com", "johnjacob", "encoded", "bio", "image");
  }

  @Test
  public void should_create_user_with_encoded_password_and_default_image() {
    when(passwordEncoder.encode(eq("secret"))).thenReturn("encoded-secret");

    User created = userService.createUser(new RegisterParam("a@b.com", "alice", "secret"));

    ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
    verify(userRepository).save(saved.capture());
    Assertions.assertSame(created, saved.getValue());
    Assertions.assertEquals("a@b.com", created.getEmail());
    Assertions.assertEquals("alice", created.getUsername());
    Assertions.assertEquals("encoded-secret", created.getPassword());
    Assertions.assertEquals("", created.getBio());
    Assertions.assertEquals("default-image", created.getImage());
  }

  @Test
  public void should_update_user_fields_and_save() {
    UpdateUserParam param =
        UpdateUserParam.builder()
            .email("new@b.com")
            .username("newname")
            .password("newpass")
            .bio("new bio")
            .image("new image")
            .build();

    userService.updateUser(new UpdateUserCommand(user, param));

    ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
    verify(userRepository).save(saved.capture());
    User updated = saved.getValue();
    Assertions.assertEquals("new@b.com", updated.getEmail());
    Assertions.assertEquals("newname", updated.getUsername());
    Assertions.assertEquals("newpass", updated.getPassword());
    Assertions.assertEquals("new bio", updated.getBio());
    Assertions.assertEquals("new image", updated.getImage());
  }

  @Test
  public void should_keep_fields_when_update_param_uses_defaults() {
    userService.updateUser(new UpdateUserCommand(user, UpdateUserParam.builder().build()));

    Assertions.assertEquals("john@jacob.com", user.getEmail());
    Assertions.assertEquals("johnjacob", user.getUsername());
    Assertions.assertEquals("encoded", user.getPassword());
    verify(userRepository).save(eq(user));
  }

  @Test
  public void should_accept_update_with_unchanged_email_and_username() {
    when(userRepository.findByEmail(eq(user.getEmail()))).thenReturn(Optional.of(user));
    when(userRepository.findByUsername(eq(user.getUsername()))).thenReturn(Optional.of(user));
    UpdateUserParam param =
        UpdateUserParam.builder().email(user.getEmail()).username(user.getUsername()).build();

    Assertions.assertTrue(updateUserValidator.isValid(new UpdateUserCommand(user, param), context));
    verify(context, never()).disableDefaultConstraintViolation();
  }

  @Test
  public void should_accept_update_with_unused_email_and_username() {
    when(userRepository.findByEmail(anyString())).thenReturn(Optional.empty());
    when(userRepository.findByUsername(anyString())).thenReturn(Optional.empty());
    UpdateUserParam param = UpdateUserParam.builder().email("free@b.com").username("free").build();

    Assertions.assertTrue(updateUserValidator.isValid(new UpdateUserCommand(user, param), context));
  }

  @Test
  public void should_reject_update_with_email_of_another_user() {
    User other = new User("taken@b.com", "other", "123", "", "");
    when(userRepository.findByEmail(eq("taken@b.com"))).thenReturn(Optional.of(other));
    when(userRepository.findByUsername(anyString())).thenReturn(Optional.empty());
    UpdateUserParam param = UpdateUserParam.builder().email("taken@b.com").build();

    Assertions.assertFalse(
        updateUserValidator.isValid(new UpdateUserCommand(user, param), context));
    verify(context).disableDefaultConstraintViolation();
    verify(context).buildConstraintViolationWithTemplate(eq("email already exist"));
    verify(context, never()).buildConstraintViolationWithTemplate(eq("username already exist"));
  }

  @Test
  public void should_reject_update_with_username_of_another_user() {
    User other = new User("other@b.com", "taken", "123", "", "");
    when(userRepository.findByEmail(anyString())).thenReturn(Optional.empty());
    when(userRepository.findByUsername(eq("taken"))).thenReturn(Optional.of(other));
    UpdateUserParam param = UpdateUserParam.builder().username("taken").build();

    Assertions.assertFalse(
        updateUserValidator.isValid(new UpdateUserCommand(user, param), context));
    verify(context).buildConstraintViolationWithTemplate(eq("username already exist"));
    verify(context, never()).buildConstraintViolationWithTemplate(eq("email already exist"));
  }

  @Test
  public void should_validate_duplicated_email() {
    when(userRepository.findByEmail(eq("taken@b.com"))).thenReturn(Optional.of(user));
    when(userRepository.findByEmail(eq("free@b.com"))).thenReturn(Optional.empty());

    Assertions.assertFalse(duplicatedEmailValidator.isValid("taken@b.com", context));
    Assertions.assertTrue(duplicatedEmailValidator.isValid("free@b.com", context));
    Assertions.assertTrue(duplicatedEmailValidator.isValid(null, context));
    Assertions.assertTrue(duplicatedEmailValidator.isValid("", context));
  }

  @Test
  public void should_validate_duplicated_username() {
    when(userRepository.findByUsername(eq("taken"))).thenReturn(Optional.of(user));
    when(userRepository.findByUsername(eq("free"))).thenReturn(Optional.empty());

    Assertions.assertFalse(duplicatedUsernameValidator.isValid("taken", context));
    Assertions.assertTrue(duplicatedUsernameValidator.isValid("free", context));
    Assertions.assertTrue(duplicatedUsernameValidator.isValid(null, context));
    Assertions.assertTrue(duplicatedUsernameValidator.isValid("", context));
  }
}

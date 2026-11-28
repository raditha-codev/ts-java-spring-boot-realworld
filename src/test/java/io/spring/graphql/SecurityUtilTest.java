package io.spring.graphql;

import io.spring.core.user.User;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class SecurityUtilTest {
  @AfterEach
  public void tearDown() {
    GraphQLTestSupport.clear();
  }

  @Test
  public void should_return_authenticated_user() {
    User user = new User("a@b.com", "alice", "123", "", "");
    GraphQLTestSupport.login(user);

    Optional<User> current = SecurityUtil.getCurrentUser();

    Assertions.assertTrue(current.isPresent());
    Assertions.assertSame(user, current.get());
  }

  @Test
  public void should_return_empty_for_anonymous_user() {
    GraphQLTestSupport.anonymous();

    Assertions.assertFalse(SecurityUtil.getCurrentUser().isPresent());
  }
}

package io.spring.graphql;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import graphql.execution.DataFetcherResult;
import graphql.schema.DataFetchingEnvironment;
import io.spring.api.exception.ResourceNotFoundException;
import io.spring.application.TagsQueryService;
import io.spring.application.UserQueryService;
import io.spring.application.data.UserData;
import io.spring.core.service.JwtService;
import io.spring.core.user.User;
import java.util.Arrays;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

public class MeDatafetcherTest {
  private UserQueryService userQueryService;
  private JwtService jwtService;
  private MeDatafetcher meDatafetcher;
  private DataFetchingEnvironment env;
  private User user;

  @BeforeEach
  public void setUp() {
    userQueryService = mock(UserQueryService.class);
    jwtService = mock(JwtService.class);
    meDatafetcher = new MeDatafetcher(userQueryService, jwtService);
    env = mock(DataFetchingEnvironment.class);
    user = new User("john@jacob.com", "johnjacob", "123", "", "");
  }

  @AfterEach
  public void tearDown() {
    GraphQLTestSupport.clear();
  }

  @Test
  public void should_return_me_with_token_from_header() {
    GraphQLTestSupport.login(user);
    when(userQueryService.findById(eq(user.getId())))
        .thenReturn(
            Optional.of(new UserData(user.getId(), user.getEmail(), user.getUsername(), "", "")));

    DataFetcherResult<io.spring.graphql.types.User> result =
        meDatafetcher.getMe("Token abc.def", env);

    Assertions.assertEquals("john@jacob.com", result.getData().getEmail());
    Assertions.assertEquals("johnjacob", result.getData().getUsername());
    Assertions.assertEquals("abc.def", result.getData().getToken());
    Assertions.assertSame(user, result.getLocalContext());
  }

  @Test
  public void should_return_null_me_without_user() {
    GraphQLTestSupport.anonymous();

    Assertions.assertNull(meDatafetcher.getMe("Token abc", env));
    verify(userQueryService, never()).findById(any());
  }

  @Test
  public void should_fail_me_when_user_data_missing() {
    GraphQLTestSupport.login(user);
    when(userQueryService.findById(eq(user.getId()))).thenReturn(Optional.empty());

    Assertions.assertThrows(
        ResourceNotFoundException.class, () -> meDatafetcher.getMe("Token abc", env));
  }

  @Test
  public void should_build_user_payload_user_with_new_token() {
    when(env.getLocalContext()).thenReturn(user);
    when(jwtService.toToken(eq(user))).thenReturn("new-token");

    DataFetcherResult<io.spring.graphql.types.User> result = meDatafetcher.getUserPayloadUser(env);

    Assertions.assertEquals("johnjacob", result.getData().getUsername());
    Assertions.assertEquals("new-token", result.getData().getToken());
    Assertions.assertSame(user, result.getLocalContext());
  }

  @Test
  public void should_return_all_tags() {
    TagsQueryService tagsQueryService = mock(TagsQueryService.class);
    when(tagsQueryService.allTags()).thenReturn(Arrays.asList("java", "spring"));

    Assertions.assertEquals(
        Arrays.asList("java", "spring"), new TagDatafetcher(tagsQueryService).getTags());
  }
}

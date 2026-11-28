package io.spring.graphql;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import graphql.schema.DataFetchingEnvironment;
import io.spring.TestHelper;
import io.spring.api.exception.ResourceNotFoundException;
import io.spring.application.ProfileQueryService;
import io.spring.application.data.ArticleData;
import io.spring.application.data.CommentData;
import io.spring.application.data.ProfileData;
import io.spring.core.user.User;
import io.spring.graphql.types.Article;
import io.spring.graphql.types.Comment;
import io.spring.graphql.types.Profile;
import io.spring.graphql.types.ProfilePayload;
import java.util.Collections;
import java.util.Optional;
import org.joda.time.DateTime;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

public class ProfileDatafetcherTest {
  private ProfileQueryService profileQueryService;
  private ProfileDatafetcher profileDatafetcher;
  private DataFetchingEnvironment env;
  private User user;

  @BeforeEach
  public void setUp() {
    profileQueryService = mock(ProfileQueryService.class);
    profileDatafetcher = new ProfileDatafetcher(profileQueryService);
    env = mock(DataFetchingEnvironment.class);
    user = new User("john@jacob.com", "johnjacob", "123", "bio", "image");
  }

  @AfterEach
  public void tearDown() {
    GraphQLTestSupport.clear();
  }

  private void profileOf(String username, User current, boolean following) {
    when(profileQueryService.findByUsername(eq(username), current == null ? isNull() : eq(current)))
        .thenReturn(
            Optional.of(new ProfileData("id", username, username + " bio", "img", following)));
  }

  @Test
  public void should_resolve_user_profile() {
    GraphQLTestSupport.login(user);
    when(env.getLocalContext()).thenReturn(user);
    profileOf("johnjacob", user, false);

    Profile profile = profileDatafetcher.getUserProfile(env);

    Assertions.assertEquals("johnjacob", profile.getUsername());
    Assertions.assertEquals("johnjacob bio", profile.getBio());
    Assertions.assertEquals("img", profile.getImage());
    Assertions.assertFalse(profile.getFollowing());
  }

  @Test
  public void should_resolve_article_author_with_following_flag() {
    GraphQLTestSupport.login(user);
    ArticleData articleData =
        TestHelper.articleDataFixture("1", new User("a", "writer", "", "", ""));
    when(env.getSource()).thenReturn(Article.newBuilder().slug(articleData.getSlug()).build());
    when(env.getLocalContext())
        .thenReturn(Collections.singletonMap(articleData.getSlug(), articleData));
    profileOf("writer", user, true);

    Profile profile = profileDatafetcher.getAuthor(env);

    Assertions.assertEquals("writer", profile.getUsername());
    Assertions.assertTrue(profile.getFollowing());
  }

  @Test
  public void should_resolve_comment_author_for_anonymous_user() {
    GraphQLTestSupport.anonymous();
    DateTime time = new DateTime(2024, 1, 1, 0, 0);
    CommentData commentData =
        new CommentData(
            "c1", "body", "a1", time, time, new ProfileData("u", "commenter", "", "", false));
    when(env.getSource()).thenReturn(Comment.newBuilder().id("c1").build());
    when(env.getLocalContext()).thenReturn(Collections.singletonMap("c1", commentData));
    profileOf("commenter", null, false);

    Profile profile = profileDatafetcher.getCommentAuthor(env);

    Assertions.assertEquals("commenter", profile.getUsername());
  }

  @Test
  public void should_query_profile_by_username_argument() {
    GraphQLTestSupport.anonymous();
    when(env.getArgument(eq("username"))).thenReturn("someone");
    profileOf("someone", null, false);

    ProfilePayload payload = profileDatafetcher.queryProfile("someone", env);

    Assertions.assertEquals("someone", payload.getProfile().getUsername());
  }

  @Test
  public void should_fail_for_unknown_profile() {
    GraphQLTestSupport.anonymous();
    when(env.getArgument(eq("username"))).thenReturn("unknown");
    when(profileQueryService.findByUsername(eq("unknown"), isNull())).thenReturn(Optional.empty());

    Assertions.assertThrows(
        ResourceNotFoundException.class, () -> profileDatafetcher.queryProfile("unknown", env));
  }
}

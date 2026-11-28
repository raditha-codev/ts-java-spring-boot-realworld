package io.spring.graphql;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.netflix.graphql.dgs.DgsDataFetchingEnvironment;
import graphql.execution.DataFetcherResult;
import graphql.schema.DataFetchingEnvironment;
import io.spring.TestHelper;
import io.spring.api.exception.ResourceNotFoundException;
import io.spring.application.ArticleQueryService;
import io.spring.application.CursorPageParameter;
import io.spring.application.CursorPager;
import io.spring.application.CursorPager.Direction;
import io.spring.application.data.ArticleData;
import io.spring.application.data.CommentData;
import io.spring.application.data.ProfileData;
import io.spring.core.user.User;
import io.spring.core.user.UserRepository;
import io.spring.graphql.types.Article;
import io.spring.graphql.types.ArticlesConnection;
import io.spring.graphql.types.Profile;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import org.joda.time.DateTime;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

public class ArticleDatafetcherTest {
  private ArticleQueryService articleQueryService;
  private UserRepository userRepository;
  private ArticleDatafetcher articleDatafetcher;
  private DgsDataFetchingEnvironment dfe;
  private User user;
  private ArticleData a1;
  private ArticleData a2;

  @BeforeEach
  public void setUp() {
    articleQueryService = mock(ArticleQueryService.class);
    userRepository = mock(UserRepository.class);
    articleDatafetcher = new ArticleDatafetcher(articleQueryService, userRepository);
    dfe = mock(DgsDataFetchingEnvironment.class);
    user = new User("john@jacob.com", "johnjacob", "123", "", "");
    a1 = TestHelper.articleDataFixture("1", user);
    a2 = TestHelper.articleDataFixture("2", user);
  }

  @AfterEach
  public void tearDown() {
    GraphQLTestSupport.clear();
  }

  private CursorPager<ArticleData> pager(Direction direction, boolean hasExtra) {
    return new CursorPager<>(new ArrayList<>(Arrays.asList(a1, a2)), direction, hasExtra);
  }

  @SuppressWarnings("unchecked")
  private CursorPageParameter<DateTime> captureFeedPage(User target) {
    ArgumentCaptor<CursorPageParameter<DateTime>> page =
        ArgumentCaptor.forClass(CursorPageParameter.class);
    verify(articleQueryService).findUserFeedWithCursor(eq(target), page.capture());
    return page.getValue();
  }

  @Test
  public void should_require_first_or_last() {
    Assertions.assertThrows(
        IllegalArgumentException.class,
        () -> articleDatafetcher.getFeed(null, null, null, null, dfe));
    Assertions.assertThrows(
        IllegalArgumentException.class,
        () -> articleDatafetcher.userFeed(null, null, null, null, dfe));
    Assertions.assertThrows(
        IllegalArgumentException.class,
        () -> articleDatafetcher.userFavorites(null, null, null, null, dfe));
    Assertions.assertThrows(
        IllegalArgumentException.class,
        () -> articleDatafetcher.userArticles(null, null, null, null, dfe));
    Assertions.assertThrows(
        IllegalArgumentException.class,
        () -> articleDatafetcher.getArticles(null, null, null, null, null, null, null, dfe));
  }

  @Test
  public void should_build_feed_connection_for_current_user() {
    GraphQLTestSupport.login(user);
    when(articleQueryService.findUserFeedWithCursor(eq(user), any()))
        .thenReturn(pager(Direction.NEXT, true));

    DataFetcherResult<ArticlesConnection> result =
        articleDatafetcher.getFeed(2, null, null, null, dfe);

    CursorPageParameter<DateTime> page = captureFeedPage(user);
    Assertions.assertEquals(2, page.getLimit());
    Assertions.assertEquals(Direction.NEXT, page.getDirection());
    ArticlesConnection connection = result.getData();
    Assertions.assertEquals(2, connection.getEdges().size());
    Assertions.assertEquals("title-1", connection.getEdges().get(0).getNode().getSlug());
    Assertions.assertEquals(a1.getCursor().toString(), connection.getEdges().get(0).getCursor());
    Assertions.assertTrue(connection.getPageInfo().isHasNextPage());
    Assertions.assertFalse(connection.getPageInfo().isHasPreviousPage());
    Map<String, ArticleData> context = (Map<String, ArticleData>) result.getLocalContext();
    Assertions.assertSame(a2, context.get("title-2"));
  }

  @Test
  public void should_page_feed_backwards_with_last_and_before() {
    GraphQLTestSupport.login(user);
    DateTime before = new DateTime(2024, 1, 1, 0, 0);
    when(articleQueryService.findUserFeedWithCursor(eq(user), any()))
        .thenReturn(pager(Direction.PREV, true));

    DataFetcherResult<ArticlesConnection> result =
        articleDatafetcher.getFeed(null, null, 3, String.valueOf(before.getMillis()), dfe);

    CursorPageParameter<DateTime> page = captureFeedPage(user);
    Assertions.assertEquals(Direction.PREV, page.getDirection());
    Assertions.assertEquals(3, page.getLimit());
    Assertions.assertEquals(before.getMillis(), page.getCursor().getMillis());
    Assertions.assertTrue(result.getData().getPageInfo().isHasPreviousPage());
  }

  @Test
  public void should_load_profile_feed_for_target_user() {
    Profile profile = Profile.newBuilder().username("johnjacob").build();
    when(dfe.getSource()).thenReturn(profile);
    when(userRepository.findByUsername(eq("johnjacob"))).thenReturn(Optional.of(user));
    when(articleQueryService.findUserFeedWithCursor(eq(user), any()))
        .thenReturn(pager(Direction.NEXT, false));

    DataFetcherResult<ArticlesConnection> first =
        articleDatafetcher.userFeed(5, null, null, null, dfe);

    Assertions.assertEquals(2, first.getData().getEdges().size());
    Assertions.assertFalse(first.getData().getPageInfo().isHasNextPage());

    articleDatafetcher.userFeed(null, null, 5, null, dfe);
    @SuppressWarnings("unchecked")
    ArgumentCaptor<CursorPageParameter<DateTime>> page =
        ArgumentCaptor.forClass(CursorPageParameter.class);
    verify(articleQueryService, org.mockito.Mockito.times(2))
        .findUserFeedWithCursor(eq(user), page.capture());
    Assertions.assertEquals(Direction.PREV, page.getAllValues().get(1).getDirection());
  }

  @Test
  public void should_fail_profile_feed_for_unknown_user() {
    when(dfe.getSource()).thenReturn(Profile.newBuilder().username("unknown").build());
    when(userRepository.findByUsername(eq("unknown"))).thenReturn(Optional.empty());

    Assertions.assertThrows(
        ResourceNotFoundException.class,
        () -> articleDatafetcher.userFeed(1, null, null, null, dfe));
    verify(articleQueryService, never()).findUserFeedWithCursor(any(), any());
  }

  @Test
  public void should_query_favorites_of_profile() {
    GraphQLTestSupport.login(user);
    when(dfe.getSource()).thenReturn(Profile.newBuilder().username("fan").build());
    when(articleQueryService.findRecentArticlesWithCursor(
            isNull(), isNull(), eq("fan"), any(), eq(user)))
        .thenReturn(pager(Direction.NEXT, false));

    DataFetcherResult<ArticlesConnection> next =
        articleDatafetcher.userFavorites(2, null, null, null, dfe);
    DataFetcherResult<ArticlesConnection> prev =
        articleDatafetcher.userFavorites(null, null, 2, null, dfe);

    Assertions.assertEquals(2, next.getData().getEdges().size());
    Assertions.assertEquals(2, prev.getData().getEdges().size());
    assertNextThenPrev(captureRecentPages(null, null, "fan", user), 2);
  }

  @Test
  public void should_query_articles_of_profile() {
    GraphQLTestSupport.anonymous();
    when(dfe.getSource()).thenReturn(Profile.newBuilder().username("writer").build());
    when(articleQueryService.findRecentArticlesWithCursor(
            isNull(), eq("writer"), isNull(), any(), isNull()))
        .thenReturn(pager(Direction.NEXT, false));

    DataFetcherResult<ArticlesConnection> next =
        articleDatafetcher.userArticles(2, null, null, null, dfe);
    DataFetcherResult<ArticlesConnection> prev =
        articleDatafetcher.userArticles(null, null, 2, null, dfe);

    Assertions.assertEquals("title-1", next.getData().getEdges().get(0).getNode().getSlug());
    Assertions.assertEquals(2, prev.getData().getEdges().size());
    assertNextThenPrev(captureRecentPages(null, "writer", null, null), 2);
  }

  @Test
  public void should_query_articles_with_filters() {
    GraphQLTestSupport.login(user);
    when(articleQueryService.findRecentArticlesWithCursor(
            eq("java"), eq("author"), eq("fan"), any(), eq(user)))
        .thenReturn(pager(Direction.NEXT, true));

    DataFetcherResult<ArticlesConnection> next =
        articleDatafetcher.getArticles(2, null, null, null, "author", "fan", "java", dfe);
    DataFetcherResult<ArticlesConnection> prev =
        articleDatafetcher.getArticles(null, null, 2, null, "author", "fan", "java", dfe);

    Assertions.assertTrue(next.getData().getPageInfo().isHasNextPage());
    Assertions.assertEquals(
        a1.getCursor().toString(), next.getData().getPageInfo().getStartCursor().getValue());
    Assertions.assertEquals(
        a2.getCursor().toString(), next.getData().getPageInfo().getEndCursor().getValue());
    Assertions.assertEquals(2, prev.getData().getEdges().size());
    assertNextThenPrev(captureRecentPages("java", "author", "fan", user), 2);
  }

  @Test
  public void should_return_empty_connection_without_cursors() {
    GraphQLTestSupport.anonymous();
    when(articleQueryService.findRecentArticlesWithCursor(any(), any(), any(), any(), any()))
        .thenReturn(new CursorPager<>(new ArrayList<>(), Direction.NEXT, false));

    DataFetcherResult<ArticlesConnection> result =
        articleDatafetcher.getArticles(10, null, null, null, null, null, null, dfe);

    Assertions.assertTrue(result.getData().getEdges().isEmpty());
    Assertions.assertNull(result.getData().getPageInfo().getStartCursor());
    Assertions.assertNull(result.getData().getPageInfo().getEndCursor());
  }

  @Test
  public void should_resolve_article_payload_article() {
    GraphQLTestSupport.login(user);
    io.spring.core.article.Article article =
        new io.spring.core.article.Article("t", "d", "b", Arrays.asList("java"), user.getId());
    DataFetchingEnvironment env = mock(DataFetchingEnvironment.class);
    when(env.getLocalContext()).thenReturn(article);
    a1.setFavorited(true);
    a1.setFavoritesCount(4);
    when(articleQueryService.findById(eq(article.getId()), eq(user))).thenReturn(Optional.of(a1));

    DataFetcherResult<Article> result = articleDatafetcher.getArticle(env);

    Assertions.assertEquals("title-1", result.getData().getSlug());
    Assertions.assertEquals("body 1", result.getData().getBody());
    Assertions.assertTrue(result.getData().getFavorited());
    Assertions.assertEquals(4, result.getData().getFavoritesCount());
    Assertions.assertSame(a1, ((Map<?, ?>) result.getLocalContext()).get("title-1"));
  }

  @Test
  public void should_fail_article_payload_when_article_missing() {
    GraphQLTestSupport.anonymous();
    io.spring.core.article.Article article =
        new io.spring.core.article.Article("t", "d", "b", Arrays.asList(), user.getId());
    DataFetchingEnvironment env = mock(DataFetchingEnvironment.class);
    when(env.getLocalContext()).thenReturn(article);
    when(articleQueryService.findById(eq(article.getId()), isNull())).thenReturn(Optional.empty());

    Assertions.assertThrows(
        ResourceNotFoundException.class, () -> articleDatafetcher.getArticle(env));
  }

  @Test
  public void should_resolve_comment_article() {
    GraphQLTestSupport.anonymous();
    DateTime time = new DateTime(2024, 1, 1, 0, 0);
    CommentData comment =
        new CommentData(
            "c1", "body", a1.getId(), time, time, new ProfileData("u", "u", "", "", false));
    DataFetchingEnvironment env = mock(DataFetchingEnvironment.class);
    when(env.getLocalContext()).thenReturn(comment);
    when(articleQueryService.findById(eq(a1.getId()), isNull())).thenReturn(Optional.of(a1));

    DataFetcherResult<Article> result = articleDatafetcher.getCommentArticle(env);

    Assertions.assertEquals("title 1", result.getData().getTitle());
    Assertions.assertSame(a1, ((Map<?, ?>) result.getLocalContext()).get("title-1"));
  }

  @Test
  public void should_find_article_by_slug() {
    GraphQLTestSupport.login(user);
    when(articleQueryService.findBySlug(eq("title-1"), eq(user))).thenReturn(Optional.of(a1));
    when(articleQueryService.findBySlug(eq("missing"), eq(user))).thenReturn(Optional.empty());

    DataFetcherResult<Article> result = articleDatafetcher.findArticleBySlug("title-1");

    Assertions.assertEquals("desc 1", result.getData().getDescription());
    Assertions.assertThrows(
        ResourceNotFoundException.class, () -> articleDatafetcher.findArticleBySlug("missing"));
  }

  @SuppressWarnings("unchecked")
  private java.util.List<CursorPageParameter<DateTime>> captureRecentPages(
      String tag, String author, String favoritedBy, User viewer) {
    ArgumentCaptor<CursorPageParameter<DateTime>> page =
        ArgumentCaptor.forClass(CursorPageParameter.class);
    verify(articleQueryService, org.mockito.Mockito.times(2))
        .findRecentArticlesWithCursor(
            eq(tag), eq(author), eq(favoritedBy), page.capture(), eq(viewer));
    return page.getAllValues();
  }

  private void assertNextThenPrev(java.util.List<CursorPageParameter<DateTime>> pages, int limit) {
    Assertions.assertEquals(Direction.NEXT, pages.get(0).getDirection());
    Assertions.assertEquals(Direction.PREV, pages.get(1).getDirection());
    Assertions.assertEquals(limit, pages.get(0).getLimit());
    Assertions.assertEquals(limit, pages.get(1).getLimit());
  }
}

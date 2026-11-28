package io.spring.application;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.spring.TestHelper;
import io.spring.application.CursorPager.Direction;
import io.spring.application.data.ArticleData;
import io.spring.application.data.ArticleDataList;
import io.spring.application.data.ArticleFavoriteCount;
import io.spring.core.user.User;
import io.spring.infrastructure.mybatis.readservice.ArticleFavoritesReadService;
import io.spring.infrastructure.mybatis.readservice.ArticleReadService;
import io.spring.infrastructure.mybatis.readservice.UserRelationshipQueryService;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import org.joda.time.DateTime;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

public class ArticleQueryServiceUnitTest {
  private ArticleReadService articleReadService;
  private UserRelationshipQueryService userRelationshipQueryService;
  private ArticleFavoritesReadService articleFavoritesReadService;
  private ArticleQueryService queryService;
  private User reader;
  private User author;

  @BeforeEach
  public void setUp() {
    articleReadService = mock(ArticleReadService.class);
    userRelationshipQueryService = mock(UserRelationshipQueryService.class);
    articleFavoritesReadService = mock(ArticleFavoritesReadService.class);
    queryService =
        new ArticleQueryService(
            articleReadService, userRelationshipQueryService, articleFavoritesReadService);
    reader = new User("reader@test.com", "reader", "123", "", "");
    author = new User("author@test.com", "author", "123", "", "");
  }

  private ArticleData article(String seed) {
    return TestHelper.articleDataFixture(seed, author);
  }

  @Test
  public void should_return_empty_when_article_not_found_by_id() {
    when(articleReadService.findById(eq("missing"))).thenReturn(null);

    Assertions.assertFalse(queryService.findById("missing", reader).isPresent());
  }

  @Test
  public void should_not_enrich_article_found_by_id_without_user() {
    ArticleData data = article("a");
    when(articleReadService.findById(eq(data.getId()))).thenReturn(data);

    Optional<ArticleData> result = queryService.findById(data.getId(), null);

    Assertions.assertTrue(result.isPresent());
    Assertions.assertFalse(result.get().isFavorited());
    verify(articleFavoritesReadService, never()).isUserFavorite(any(), any());
    verify(userRelationshipQueryService, never()).isUserFollowing(any(), any());
  }

  @Test
  public void should_enrich_article_found_by_id_with_user() {
    ArticleData data = article("a");
    when(articleReadService.findById(eq(data.getId()))).thenReturn(data);
    when(articleFavoritesReadService.isUserFavorite(eq(reader.getId()), eq(data.getId())))
        .thenReturn(true);
    when(articleFavoritesReadService.articleFavoriteCount(eq(data.getId()))).thenReturn(5);
    when(userRelationshipQueryService.isUserFollowing(eq(reader.getId()), eq(author.getId())))
        .thenReturn(true);

    ArticleData result = queryService.findById(data.getId(), reader).get();

    Assertions.assertTrue(result.isFavorited());
    Assertions.assertEquals(5, result.getFavoritesCount());
    Assertions.assertTrue(result.getProfileData().isFollowing());
  }

  @Test
  public void should_return_empty_when_article_not_found_by_slug() {
    when(articleReadService.findBySlug(eq("missing"))).thenReturn(null);

    Assertions.assertFalse(queryService.findBySlug("missing", reader).isPresent());
  }

  @Test
  public void should_find_article_by_slug_with_and_without_user() {
    ArticleData data = article("a");
    when(articleReadService.findBySlug(eq(data.getSlug()))).thenReturn(data);
    when(articleFavoritesReadService.articleFavoriteCount(eq(data.getId()))).thenReturn(2);

    ArticleData anonymous = queryService.findBySlug(data.getSlug(), null).get();
    Assertions.assertEquals(0, anonymous.getFavoritesCount());

    ArticleData withUser = queryService.findBySlug(data.getSlug(), reader).get();
    Assertions.assertEquals(2, withUser.getFavoritesCount());
    Assertions.assertFalse(withUser.isFavorited());
    Assertions.assertFalse(withUser.getProfileData().isFollowing());
  }

  @Test
  public void should_return_empty_cursor_page_when_no_articles() {
    CursorPageParameter<DateTime> page = new CursorPageParameter<>(null, 2, Direction.NEXT);
    when(articleReadService.findArticlesWithCursor(any(), any(), any(), eq(page)))
        .thenReturn(new ArrayList<>());

    CursorPager<ArticleData> result =
        queryService.findRecentArticlesWithCursor(null, null, null, page, reader);

    Assertions.assertTrue(result.getData().isEmpty());
    Assertions.assertFalse(result.hasNext());
    Assertions.assertNull(result.getStartCursor());
    verify(articleReadService, never()).findArticles(anyList());
  }

  @Test
  public void should_detect_and_remove_extra_article_for_next_page() {
    CursorPageParameter<DateTime> page = new CursorPageParameter<>(null, 2, Direction.NEXT);
    when(articleReadService.findArticlesWithCursor(any(), any(), any(), eq(page)))
        .thenReturn(new ArrayList<>(Arrays.asList("1", "2", "3")));
    ArticleData a1 = article("1");
    ArticleData a2 = article("2");
    when(articleReadService.findArticles(anyList())).thenReturn(Arrays.asList(a1, a2));
    when(articleFavoritesReadService.articlesFavoriteCount(anyList()))
        .thenReturn(
            Arrays.asList(
                new ArticleFavoriteCount(a1.getId(), 3), new ArticleFavoriteCount(a2.getId(), 0)));
    when(articleFavoritesReadService.userFavorites(anyList(), eq(reader)))
        .thenReturn(new HashSet<>(Collections.singletonList(a2.getId())));
    when(userRelationshipQueryService.followingAuthors(eq(reader.getId()), anyList()))
        .thenReturn(new HashSet<>(Collections.singletonList(author.getId())));

    CursorPager<ArticleData> result =
        queryService.findRecentArticlesWithCursor("tag", null, null, page, reader);

    @SuppressWarnings("unchecked")
    ArgumentCaptor<List<String>> ids = ArgumentCaptor.forClass(List.class);
    verify(articleReadService).findArticles(ids.capture());
    Assertions.assertEquals(Arrays.asList("1", "2"), ids.getValue());
    Assertions.assertTrue(result.hasNext());
    Assertions.assertFalse(result.hasPrevious());
    Assertions.assertEquals(3, a1.getFavoritesCount());
    Assertions.assertFalse(a1.isFavorited());
    Assertions.assertTrue(a2.isFavorited());
    Assertions.assertTrue(a1.getProfileData().isFollowing());
  }

  @Test
  public void should_reverse_order_for_previous_page_without_user() {
    CursorPageParameter<DateTime> page = new CursorPageParameter<>(null, 5, Direction.PREV);
    when(articleReadService.findArticlesWithCursor(any(), any(), any(), eq(page)))
        .thenReturn(new ArrayList<>(Arrays.asList("1", "2", "3")));
    when(articleReadService.findArticles(anyList())).thenReturn(new ArrayList<>());
    when(articleFavoritesReadService.articlesFavoriteCount(anyList()))
        .thenReturn(new ArrayList<>());

    CursorPager<ArticleData> result =
        queryService.findRecentArticlesWithCursor(null, null, null, page, null);

    @SuppressWarnings("unchecked")
    ArgumentCaptor<List<String>> ids = ArgumentCaptor.forClass(List.class);
    verify(articleReadService).findArticles(ids.capture());
    Assertions.assertEquals(Arrays.asList("3", "2", "1"), ids.getValue());
    Assertions.assertFalse(result.hasPrevious());
    verify(articleFavoritesReadService, never()).userFavorites(anyList(), any());
  }

  @Test
  public void should_return_empty_feed_cursor_when_following_nobody() {
    when(userRelationshipQueryService.followedUsers(eq(reader.getId())))
        .thenReturn(new ArrayList<>());

    CursorPager<ArticleData> result =
        queryService.findUserFeedWithCursor(
            reader, new CursorPageParameter<>(null, 10, Direction.NEXT));

    Assertions.assertTrue(result.getData().isEmpty());
    Assertions.assertFalse(result.hasNext());
  }

  @Test
  public void should_page_user_feed_with_cursor() {
    List<String> followed = Collections.singletonList(author.getId());
    when(userRelationshipQueryService.followedUsers(eq(reader.getId()))).thenReturn(followed);
    ArticleData a1 = article("1");
    ArticleData a2 = article("2");
    ArticleData a3 = article("3");
    CursorPageParameter<DateTime> page = new CursorPageParameter<>(null, 2, Direction.PREV);
    when(articleReadService.findArticlesOfAuthorsWithCursor(eq(followed), eq(page)))
        .thenReturn(new ArrayList<>(Arrays.asList(a1, a2, a3)));
    when(articleFavoritesReadService.articlesFavoriteCount(anyList()))
        .thenReturn(
            Arrays.asList(
                new ArticleFavoriteCount(a1.getId(), 1), new ArticleFavoriteCount(a2.getId(), 2)));
    when(articleFavoritesReadService.userFavorites(anyList(), eq(reader)))
        .thenReturn(new HashSet<>());
    when(userRelationshipQueryService.followingAuthors(eq(reader.getId()), anyList()))
        .thenReturn(new HashSet<>(followed));

    CursorPager<ArticleData> result = queryService.findUserFeedWithCursor(reader, page);

    Assertions.assertEquals(Arrays.asList(a2, a1), result.getData());
    Assertions.assertTrue(result.hasPrevious());
    Assertions.assertFalse(result.hasNext());
    Assertions.assertTrue(a1.getProfileData().isFollowing());
  }

  @Test
  public void should_return_empty_article_list_with_total_count() {
    Page page = new Page();
    when(articleReadService.queryArticles(any(), any(), any(), eq(page)))
        .thenReturn(new ArrayList<>());
    when(articleReadService.countArticle(any(), any(), any())).thenReturn(7);

    ArticleDataList result = queryService.findRecentArticles(null, null, null, page, reader);

    Assertions.assertTrue(result.getArticleDatas().isEmpty());
    Assertions.assertEquals(7, result.getCount());
  }

  @Test
  public void should_return_empty_feed_when_following_nobody() {
    when(userRelationshipQueryService.followedUsers(eq(reader.getId())))
        .thenReturn(new ArrayList<>());

    ArticleDataList result = queryService.findUserFeed(reader, new Page());

    Assertions.assertEquals(0, result.getCount());
    Assertions.assertTrue(result.getArticleDatas().isEmpty());
    verify(articleReadService, never()).countFeedSize(anyList());
  }
}

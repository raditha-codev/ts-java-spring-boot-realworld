package io.spring.application;

import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.spring.application.CursorPager.Direction;
import io.spring.application.data.CommentData;
import io.spring.application.data.ProfileData;
import io.spring.core.user.User;
import io.spring.infrastructure.mybatis.readservice.CommentReadService;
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

public class CommentQueryServiceUnitTest {
  private CommentReadService commentReadService;
  private UserRelationshipQueryService userRelationshipQueryService;
  private CommentQueryService commentQueryService;
  private User reader;

  @BeforeEach
  public void setUp() {
    commentReadService = mock(CommentReadService.class);
    userRelationshipQueryService = mock(UserRelationshipQueryService.class);
    commentQueryService = new CommentQueryService(commentReadService, userRelationshipQueryService);
    reader = new User("reader@test.com", "reader", "123", "", "");
  }

  private CommentData comment(String id, String authorId) {
    DateTime time = new DateTime(2024, 1, 1, 0, 0);
    return new CommentData(
        id,
        "body " + id,
        "article",
        time,
        time,
        new ProfileData(authorId, authorId, "", "", false));
  }

  @Test
  public void should_return_empty_when_comment_not_found() {
    when(commentReadService.findById(eq("missing"))).thenReturn(null);

    Assertions.assertFalse(commentQueryService.findById("missing", reader).isPresent());
  }

  @Test
  public void should_set_following_on_comment_found_by_id() {
    CommentData data = comment("c1", "author1");
    when(commentReadService.findById(eq("c1"))).thenReturn(data);
    when(userRelationshipQueryService.isUserFollowing(eq(reader.getId()), eq("author1")))
        .thenReturn(true);

    Optional<CommentData> result = commentQueryService.findById("c1", reader);

    Assertions.assertTrue(result.isPresent());
    Assertions.assertTrue(result.get().getProfileData().isFollowing());
  }

  @Test
  public void should_mark_followed_authors_in_article_comments() {
    CommentData followed = comment("c1", "author1");
    CommentData other = comment("c2", "author2");
    when(commentReadService.findByArticleId(eq("article")))
        .thenReturn(Arrays.asList(followed, other));
    when(userRelationshipQueryService.followingAuthors(eq(reader.getId()), anyList()))
        .thenReturn(new HashSet<>(Collections.singletonList("author1")));

    List<CommentData> result = commentQueryService.findByArticleId("article", reader);

    Assertions.assertEquals(2, result.size());
    Assertions.assertTrue(followed.getProfileData().isFollowing());
    Assertions.assertFalse(other.getProfileData().isFollowing());
  }

  @Test
  public void should_not_query_relations_for_anonymous_article_comments() {
    when(commentReadService.findByArticleId(eq("article")))
        .thenReturn(Collections.singletonList(comment("c1", "author1")));

    List<CommentData> result = commentQueryService.findByArticleId("article", null);

    Assertions.assertEquals(1, result.size());
    verify(userRelationshipQueryService, never()).followingAuthors(eq(null), anyList());
  }

  @Test
  public void should_return_empty_cursor_page_when_no_comments() {
    CursorPageParameter<DateTime> page = new CursorPageParameter<>(null, 2, Direction.NEXT);
    when(commentReadService.findByArticleIdWithCursor(eq("article"), eq(page)))
        .thenReturn(new ArrayList<>());

    CursorPager<CommentData> result =
        commentQueryService.findByArticleIdWithCursor("article", reader, page);

    Assertions.assertTrue(result.getData().isEmpty());
    Assertions.assertFalse(result.hasNext());
    Assertions.assertNull(result.getEndCursor());
  }

  @Test
  public void should_remove_extra_comment_and_mark_followed_for_next_page() {
    CommentData c1 = comment("c1", "author1");
    CommentData c2 = comment("c2", "author2");
    CommentData c3 = comment("c3", "author1");
    CursorPageParameter<DateTime> page = new CursorPageParameter<>(null, 2, Direction.NEXT);
    when(commentReadService.findByArticleIdWithCursor(eq("article"), eq(page)))
        .thenReturn(new ArrayList<>(Arrays.asList(c1, c2, c3)));
    when(userRelationshipQueryService.followingAuthors(eq(reader.getId()), anyList()))
        .thenReturn(new HashSet<>(Collections.singletonList("author1")));

    CursorPager<CommentData> result =
        commentQueryService.findByArticleIdWithCursor("article", reader, page);

    Assertions.assertEquals(Arrays.asList(c1, c2), result.getData());
    Assertions.assertTrue(result.hasNext());
    Assertions.assertTrue(c1.getProfileData().isFollowing());
    Assertions.assertFalse(c2.getProfileData().isFollowing());
  }

  @Test
  public void should_reverse_comments_for_previous_page_without_user() {
    CommentData c1 = comment("c1", "author1");
    CommentData c2 = comment("c2", "author2");
    CursorPageParameter<DateTime> page = new CursorPageParameter<>(null, 5, Direction.PREV);
    when(commentReadService.findByArticleIdWithCursor(eq("article"), eq(page)))
        .thenReturn(new ArrayList<>(Arrays.asList(c1, c2)));

    CursorPager<CommentData> result =
        commentQueryService.findByArticleIdWithCursor("article", null, page);

    Assertions.assertEquals(Arrays.asList(c2, c1), result.getData());
    Assertions.assertFalse(result.hasPrevious());
    verify(userRelationshipQueryService, never()).followingAuthors(eq(null), anyList());
  }
}

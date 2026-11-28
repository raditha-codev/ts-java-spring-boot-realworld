package io.spring.graphql;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.netflix.graphql.dgs.DgsDataFetchingEnvironment;
import graphql.execution.DataFetcherResult;
import io.spring.TestHelper;
import io.spring.application.CommentQueryService;
import io.spring.application.CursorPageParameter;
import io.spring.application.CursorPager;
import io.spring.application.CursorPager.Direction;
import io.spring.application.data.ArticleData;
import io.spring.application.data.CommentData;
import io.spring.application.data.ProfileData;
import io.spring.core.user.User;
import io.spring.graphql.types.Article;
import io.spring.graphql.types.Comment;
import io.spring.graphql.types.CommentsConnection;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import org.joda.time.DateTime;
import org.joda.time.format.ISODateTimeFormat;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

public class CommentDatafetcherTest {
  private CommentQueryService commentQueryService;
  private CommentDatafetcher commentDatafetcher;
  private DgsDataFetchingEnvironment dfe;
  private User user;
  private ArticleData articleData;
  private CommentData c1;
  private CommentData c2;

  @BeforeEach
  public void setUp() {
    commentQueryService = mock(CommentQueryService.class);
    commentDatafetcher = new CommentDatafetcher(commentQueryService);
    dfe = mock(DgsDataFetchingEnvironment.class);
    user = new User("john@jacob.com", "johnjacob", "123", "", "");
    articleData = TestHelper.articleDataFixture("1", user);
    c1 = comment("c1", new DateTime(2024, 1, 1, 0, 0));
    c2 = comment("c2", new DateTime(2024, 1, 2, 0, 0));
  }

  @AfterEach
  public void tearDown() {
    GraphQLTestSupport.clear();
  }

  private CommentData comment(String id, DateTime time) {
    return new CommentData(
        id,
        "body " + id,
        articleData.getId(),
        time,
        time,
        new ProfileData("u", "u", "", "", false));
  }

  private void articleSource() {
    when(dfe.getSource()).thenReturn(Article.newBuilder().slug(articleData.getSlug()).build());
    when(dfe.getLocalContext())
        .thenReturn(Collections.singletonMap(articleData.getSlug(), articleData));
  }

  @Test
  public void should_build_comment_payload_comment() {
    when(dfe.getLocalContext()).thenReturn(c1);

    DataFetcherResult<Comment> result = commentDatafetcher.getComment(dfe);

    Assertions.assertEquals("c1", result.getData().getId());
    Assertions.assertEquals("body c1", result.getData().getBody());
    Assertions.assertEquals(
        ISODateTimeFormat.dateTime().withZoneUTC().print(c1.getCreatedAt()),
        result.getData().getCreatedAt());
    Assertions.assertSame(c1, ((Map<?, ?>) result.getLocalContext()).get("c1"));
  }

  @Test
  public void should_require_first_or_last_for_comments() {
    Assertions.assertThrows(
        IllegalArgumentException.class,
        () -> commentDatafetcher.articleComments(null, null, null, null, dfe));
  }

  @Test
  public void should_page_article_comments_forward() {
    GraphQLTestSupport.login(user);
    articleSource();
    when(commentQueryService.findByArticleIdWithCursor(eq(articleData.getId()), eq(user), any()))
        .thenReturn(
            new CursorPager<>(new ArrayList<>(Arrays.asList(c1, c2)), Direction.NEXT, true));

    DataFetcherResult<CommentsConnection> result =
        commentDatafetcher.articleComments(2, null, null, null, dfe);

    @SuppressWarnings("unchecked")
    ArgumentCaptor<CursorPageParameter<DateTime>> page =
        ArgumentCaptor.forClass(CursorPageParameter.class);
    verify(commentQueryService)
        .findByArticleIdWithCursor(eq(articleData.getId()), eq(user), page.capture());
    Assertions.assertEquals(Direction.NEXT, page.getValue().getDirection());
    Assertions.assertEquals(2, page.getValue().getLimit());
    CommentsConnection connection = result.getData();
    Assertions.assertEquals(2, connection.getEdges().size());
    Assertions.assertEquals("c1", connection.getEdges().get(0).getNode().getId());
    Assertions.assertEquals(c2.getCursor().toString(), connection.getEdges().get(1).getCursor());
    Assertions.assertTrue(connection.getPageInfo().isHasNextPage());
    Assertions.assertSame(c2, ((Map<?, ?>) result.getLocalContext()).get("c2"));
  }

  @Test
  public void should_page_article_comments_backward_for_anonymous_user() {
    GraphQLTestSupport.anonymous();
    articleSource();
    DateTime before = new DateTime(2024, 2, 1, 0, 0);
    when(commentQueryService.findByArticleIdWithCursor(eq(articleData.getId()), isNull(), any()))
        .thenReturn(new CursorPager<>(new ArrayList<>(), Direction.PREV, false));

    DataFetcherResult<CommentsConnection> result =
        commentDatafetcher.articleComments(null, null, 5, String.valueOf(before.getMillis()), dfe);

    @SuppressWarnings("unchecked")
    ArgumentCaptor<CursorPageParameter<DateTime>> page =
        ArgumentCaptor.forClass(CursorPageParameter.class);
    verify(commentQueryService)
        .findByArticleIdWithCursor(eq(articleData.getId()), isNull(), page.capture());
    Assertions.assertEquals(Direction.PREV, page.getValue().getDirection());
    Assertions.assertEquals(before.getMillis(), page.getValue().getCursor().getMillis());
    Assertions.assertTrue(result.getData().getEdges().isEmpty());
    Assertions.assertNull(result.getData().getPageInfo().getStartCursor());
  }
}

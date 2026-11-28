package io.spring.graphql;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import graphql.execution.DataFetcherResult;
import io.spring.api.exception.NoAuthorizationException;
import io.spring.api.exception.ResourceNotFoundException;
import io.spring.application.CommentQueryService;
import io.spring.application.data.CommentData;
import io.spring.application.data.ProfileData;
import io.spring.core.article.Article;
import io.spring.core.article.ArticleRepository;
import io.spring.core.comment.Comment;
import io.spring.core.comment.CommentRepository;
import io.spring.core.user.User;
import io.spring.graphql.exception.AuthenticationException;
import io.spring.graphql.types.CommentPayload;
import java.util.Arrays;
import java.util.Optional;
import org.joda.time.DateTime;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

public class CommentMutationTest {
  private ArticleRepository articleRepository;
  private CommentRepository commentRepository;
  private CommentQueryService commentQueryService;
  private CommentMutation commentMutation;
  private User author;
  private User commenter;
  private User stranger;
  private Article article;

  @BeforeEach
  public void setUp() {
    articleRepository = Mockito.mock(ArticleRepository.class);
    commentRepository = Mockito.mock(CommentRepository.class);
    commentQueryService = Mockito.mock(CommentQueryService.class);
    commentMutation =
        new CommentMutation(articleRepository, commentRepository, commentQueryService);
    author = new User("author@b.com", "author", "123", "", "");
    commenter = new User("commenter@b.com", "commenter", "123", "", "");
    stranger = new User("stranger@b.com", "stranger", "123", "", "");
    article = new Article("title", "desc", "body", Arrays.asList("java"), author.getId());
    when(articleRepository.findBySlug(eq("title"))).thenReturn(Optional.of(article));
  }

  @AfterEach
  public void tearDown() {
    GraphQLTestSupport.clear();
  }

  @Test
  public void should_add_comment() {
    GraphQLTestSupport.login(commenter);
    DateTime time = new DateTime(2024, 1, 1, 0, 0);
    when(commentQueryService.findById(any(), eq(commenter)))
        .thenAnswer(
            inv ->
                Optional.of(
                    new CommentData(
                        inv.getArgument(0),
                        "nice",
                        article.getId(),
                        time,
                        time,
                        new ProfileData(
                            commenter.getId(), commenter.getUsername(), "", "", false))));

    DataFetcherResult<CommentPayload> result = commentMutation.createComment("title", "nice");

    ArgumentCaptor<Comment> saved = ArgumentCaptor.forClass(Comment.class);
    verify(commentRepository).save(saved.capture());
    Assertions.assertEquals("nice", saved.getValue().getBody());
    Assertions.assertEquals(commenter.getId(), saved.getValue().getUserId());
    Assertions.assertEquals(article.getId(), saved.getValue().getArticleId());
    CommentData data = (CommentData) result.getLocalContext();
    Assertions.assertEquals(saved.getValue().getId(), data.getId());
  }

  @Test
  public void should_reject_add_comment_without_login() {
    GraphQLTestSupport.anonymous();

    Assertions.assertThrows(
        AuthenticationException.class, () -> commentMutation.createComment("title", "nice"));
    verify(commentRepository, never()).save(any());
  }

  @Test
  public void should_reject_add_comment_to_missing_article() {
    GraphQLTestSupport.login(commenter);
    when(articleRepository.findBySlug(eq("missing"))).thenReturn(Optional.empty());

    Assertions.assertThrows(
        ResourceNotFoundException.class, () -> commentMutation.createComment("missing", "nice"));
  }

  @Test
  public void should_delete_comment_by_comment_author() {
    GraphQLTestSupport.login(commenter);
    Comment comment = new Comment("nice", commenter.getId(), article.getId());
    when(commentRepository.findById(eq(article.getId()), eq(comment.getId())))
        .thenReturn(Optional.of(comment));

    Assertions.assertTrue(commentMutation.removeComment("title", comment.getId()).getSuccess());
    verify(commentRepository).remove(eq(comment));
  }

  @Test
  public void should_reject_delete_comment_by_non_author() {
    GraphQLTestSupport.login(stranger);
    Comment comment = new Comment("nice", commenter.getId(), article.getId());
    when(commentRepository.findById(eq(article.getId()), eq(comment.getId())))
        .thenReturn(Optional.of(comment));

    Assertions.assertThrows(
        NoAuthorizationException.class,
        () -> commentMutation.removeComment("title", comment.getId()));
    verify(commentRepository, never()).remove(any());
  }

  @Test
  public void should_fail_to_delete_missing_comment() {
    GraphQLTestSupport.login(commenter);
    when(commentRepository.findById(eq(article.getId()), eq("missing")))
        .thenReturn(Optional.empty());

    Assertions.assertThrows(
        ResourceNotFoundException.class, () -> commentMutation.removeComment("title", "missing"));
  }
}

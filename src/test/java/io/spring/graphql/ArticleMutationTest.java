package io.spring.graphql;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.willAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import graphql.execution.DataFetcherResult;
import io.spring.api.exception.NoAuthorizationException;
import io.spring.api.exception.ResourceNotFoundException;
import io.spring.application.article.ArticleCommandService;
import io.spring.application.article.NewArticleParam;
import io.spring.application.article.UpdateArticleParam;
import io.spring.core.article.Article;
import io.spring.core.article.ArticleRepository;
import io.spring.core.favorite.ArticleFavorite;
import io.spring.core.favorite.ArticleFavoriteRepository;
import io.spring.core.user.User;
import io.spring.graphql.exception.AuthenticationException;
import io.spring.graphql.types.ArticlePayload;
import io.spring.graphql.types.CreateArticleInput;
import io.spring.graphql.types.DeletionStatus;
import io.spring.graphql.types.UpdateArticleInput;
import java.util.Arrays;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

public class ArticleMutationTest {
  private ArticleCommandService articleCommandService;
  private ArticleFavoriteRepository articleFavoriteRepository;
  private ArticleRepository articleRepository;
  private ArticleMutation articleMutation;
  private User author;
  private User other;
  private Article article;

  @BeforeEach
  public void setUp() {
    articleCommandService = Mockito.mock(ArticleCommandService.class);
    articleFavoriteRepository = Mockito.mock(ArticleFavoriteRepository.class);
    articleRepository = Mockito.mock(ArticleRepository.class);
    articleMutation =
        new ArticleMutation(articleCommandService, articleFavoriteRepository, articleRepository);
    author = new User("author@b.com", "author", "123", "", "");
    other = new User("other@b.com", "other", "123", "", "");
    article = new Article("title", "desc", "body", Arrays.asList("java"), author.getId());
  }

  @AfterEach
  public void tearDown() {
    GraphQLTestSupport.clear();
  }

  @Test
  public void should_create_article_with_empty_tag_list_when_tags_missing() {
    GraphQLTestSupport.login(author);
    when(articleCommandService.createArticle(any(), eq(author))).thenReturn(article);
    CreateArticleInput input =
        CreateArticleInput.newBuilder().title("title").description("desc").body("body").build();

    DataFetcherResult<ArticlePayload> result = articleMutation.createArticle(input);

    ArgumentCaptor<NewArticleParam> param = ArgumentCaptor.forClass(NewArticleParam.class);
    verify(articleCommandService).createArticle(param.capture(), eq(author));
    Assertions.assertEquals("title", param.getValue().getTitle());
    Assertions.assertTrue(param.getValue().getTagList().isEmpty());
    Assertions.assertSame(article, result.getLocalContext());
    Assertions.assertNotNull(result.getData());
  }

  @Test
  public void should_reject_create_article_without_login() {
    GraphQLTestSupport.anonymous();
    CreateArticleInput input = CreateArticleInput.newBuilder().title("title").build();

    Assertions.assertThrows(
        AuthenticationException.class, () -> articleMutation.createArticle(input));
    verify(articleCommandService, never()).createArticle(any(), any());
  }

  @Test
  public void should_update_article_by_author() {
    GraphQLTestSupport.login(author);
    when(articleRepository.findBySlug(eq("title"))).thenReturn(Optional.of(article));
    when(articleCommandService.updateArticle(eq(article), any())).thenReturn(article);
    UpdateArticleInput changes =
        UpdateArticleInput.newBuilder().title("new").body("new body").description("d").build();

    DataFetcherResult<ArticlePayload> result = articleMutation.updateArticle("title", changes);

    ArgumentCaptor<UpdateArticleParam> param = ArgumentCaptor.forClass(UpdateArticleParam.class);
    verify(articleCommandService).updateArticle(eq(article), param.capture());
    Assertions.assertEquals("new", param.getValue().getTitle());
    Assertions.assertEquals("new body", param.getValue().getBody());
    Assertions.assertEquals("d", param.getValue().getDescription());
    Assertions.assertSame(article, result.getLocalContext());
  }

  @Test
  public void should_reject_update_by_non_author() {
    GraphQLTestSupport.login(other);
    when(articleRepository.findBySlug(eq("title"))).thenReturn(Optional.of(article));
    UpdateArticleInput changes = UpdateArticleInput.newBuilder().title("new").build();

    Assertions.assertThrows(
        NoAuthorizationException.class, () -> articleMutation.updateArticle("title", changes));
    verify(articleCommandService, never()).updateArticle(any(), any());
  }

  @Test
  public void should_fail_update_of_missing_article() {
    GraphQLTestSupport.login(author);
    when(articleRepository.findBySlug(eq("missing"))).thenReturn(Optional.empty());

    Assertions.assertThrows(
        ResourceNotFoundException.class,
        () -> articleMutation.updateArticle("missing", UpdateArticleInput.newBuilder().build()));
  }

  @Test
  public void should_favorite_article() {
    GraphQLTestSupport.login(other);
    when(articleRepository.findBySlug(eq("title"))).thenReturn(Optional.of(article));

    DataFetcherResult<ArticlePayload> result = articleMutation.favoriteArticle("title");

    ArgumentCaptor<ArticleFavorite> favorite = ArgumentCaptor.forClass(ArticleFavorite.class);
    verify(articleFavoriteRepository).save(favorite.capture());
    Assertions.assertEquals(article.getId(), favorite.getValue().getArticleId());
    Assertions.assertEquals(other.getId(), favorite.getValue().getUserId());
    Assertions.assertSame(article, result.getLocalContext());
  }

  @Test
  public void should_unfavorite_article_when_favorited() {
    GraphQLTestSupport.login(other);
    when(articleRepository.findBySlug(eq("title"))).thenReturn(Optional.of(article));
    ArticleFavorite favorite = new ArticleFavorite(article.getId(), other.getId());
    willAnswer(inv -> Optional.of(favorite))
        .given(articleFavoriteRepository)
        .find(eq(article.getId()), eq(other.getId()));

    DataFetcherResult<ArticlePayload> result = articleMutation.unfavoriteArticle("title");

    verify(articleFavoriteRepository).remove(eq(favorite));
    Assertions.assertSame(article, result.getLocalContext());
  }

  @Test
  public void should_not_remove_anything_when_unfavoriting_not_favorited_article() {
    GraphQLTestSupport.login(other);
    when(articleRepository.findBySlug(eq("title"))).thenReturn(Optional.of(article));
    when(articleFavoriteRepository.find(any(), any())).thenReturn(Optional.empty());

    Assertions.assertSame(article, articleMutation.unfavoriteArticle("title").getLocalContext());
    verify(articleFavoriteRepository, never()).remove(any());
  }

  @Test
  public void should_delete_article_by_author() {
    GraphQLTestSupport.login(author);
    when(articleRepository.findBySlug(eq("title"))).thenReturn(Optional.of(article));

    DeletionStatus status = articleMutation.deleteArticle("title");

    Assertions.assertTrue(status.getSuccess());
    verify(articleRepository).remove(eq(article));
  }

  @Test
  public void should_reject_delete_by_non_author() {
    GraphQLTestSupport.login(other);
    when(articleRepository.findBySlug(eq("title"))).thenReturn(Optional.of(article));

    Assertions.assertThrows(
        NoAuthorizationException.class, () -> articleMutation.deleteArticle("title"));
    verify(articleRepository, never()).remove(any());
  }
}

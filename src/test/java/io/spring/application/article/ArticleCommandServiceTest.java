package io.spring.application.article;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.spring.TestHelper;
import io.spring.application.ArticleQueryService;
import io.spring.core.article.Article;
import io.spring.core.article.ArticleRepository;
import io.spring.core.article.Tag;
import io.spring.core.user.User;
import java.util.Arrays;
import java.util.Optional;
import java.util.stream.Collectors;
import javax.validation.ConstraintValidatorContext;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

public class ArticleCommandServiceTest {
  @Mock private ArticleRepository articleRepository;

  @Mock private ArticleQueryService articleQueryService;

  @InjectMocks private DuplicatedArticleValidator duplicatedArticleValidator;

  private ArticleCommandService articleCommandService;

  private User user;

  @BeforeEach
  public void setUp() throws Exception {
    MockitoAnnotations.openMocks(this);
    articleCommandService = new ArticleCommandService(articleRepository);
    user = new User("john@jacob.com", "johnjacob", "123", "", "");
  }

  @Test
  public void should_create_article_for_creator() {
    NewArticleParam param =
        NewArticleParam.builder()
            .title("Hello World")
            .description("desc")
            .body("body")
            .tagList(Arrays.asList("java", "java", "spring"))
            .build();

    Article article = articleCommandService.createArticle(param, user);

    ArgumentCaptor<Article> saved = ArgumentCaptor.forClass(Article.class);
    verify(articleRepository).save(saved.capture());
    Assertions.assertSame(article, saved.getValue());
    Assertions.assertEquals("hello-world", article.getSlug());
    Assertions.assertEquals(user.getId(), article.getUserId());
    Assertions.assertEquals(
        2, article.getTags().stream().map(Tag::getName).collect(Collectors.toSet()).size());
  }

  @Test
  public void should_update_article_and_save() {
    Article article = new Article("Old Title", "old", "old body", Arrays.asList(), user.getId());

    Article updated =
        articleCommandService.updateArticle(
            article, new UpdateArticleParam("New Title", "new body", "new desc"));

    verify(articleRepository).save(eq(article));
    Assertions.assertEquals("New Title", updated.getTitle());
    Assertions.assertEquals("new-title", updated.getSlug());
    Assertions.assertEquals("new body", updated.getBody());
    Assertions.assertEquals("new desc", updated.getDescription());
  }

  @Test
  public void should_reject_duplicated_article_title() {
    when(articleQueryService.findBySlug(eq("hello-world"), isNull()))
        .thenReturn(Optional.of(TestHelper.articleDataFixture("1", user)));

    Assertions.assertFalse(
        duplicatedArticleValidator.isValid("Hello World", mock(ConstraintValidatorContext.class)));
  }

  @Test
  public void should_accept_new_article_title() {
    when(articleQueryService.findBySlug(eq("brand-new"), isNull())).thenReturn(Optional.empty());

    Assertions.assertTrue(
        duplicatedArticleValidator.isValid("Brand New", mock(ConstraintValidatorContext.class)));
  }
}

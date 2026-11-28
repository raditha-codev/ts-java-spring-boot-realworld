package io.spring.core.domain;

import io.spring.core.article.Article;
import io.spring.core.article.Tag;
import io.spring.core.comment.Comment;
import io.spring.core.favorite.ArticleFavorite;
import io.spring.core.user.FollowRelation;
import io.spring.core.user.User;
import java.util.Arrays;
import java.util.HashSet;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class DomainEqualityTest {

  @Test
  public void users_are_equal_only_when_ids_match() {
    User user = new User("a@b.com", "alice", "123", "", "");
    User sameDataOtherId = new User("a@b.com", "alice", "123", "", "");

    Assertions.assertEquals(user, user);
    Assertions.assertNotEquals(user, sameDataOtherId);
    Assertions.assertNotEquals(user, null);
    Assertions.assertNotEquals(user, "alice");
    Assertions.assertEquals(2, new HashSet<>(Arrays.asList(user, sameDataOtherId, user)).size());
  }

  @Test
  public void articles_are_equal_only_when_ids_match() {
    Article article = new Article("title", "desc", "body", Arrays.asList("java"), "user");
    Article same = new Article("title", "desc", "body", Arrays.asList("java"), "user");

    Assertions.assertEquals(article, article);
    Assertions.assertEquals(article.hashCode(), article.hashCode());
    Assertions.assertNotEquals(article, same);
    Assertions.assertNotEquals(article, null);
  }

  @Test
  public void article_tags_are_deduplicated_by_name() {
    Tag java = new Tag("java");
    Tag javaAgain = new Tag("java");

    Assertions.assertEquals(java, javaAgain);
    Assertions.assertEquals(java.hashCode(), javaAgain.hashCode());
    Assertions.assertNotEquals(java, new Tag("spring"));
    Assertions.assertNotEquals(java.getId(), javaAgain.getId());

    Article article = new Article("t", "d", "b", Arrays.asList("java", "java", "spring"), "u");
    Assertions.assertEquals(2, article.getTags().size());
  }

  @Test
  public void comments_are_equal_only_when_ids_match() {
    Comment comment = new Comment("body", "user", "article");
    Comment same = new Comment("body", "user", "article");

    Assertions.assertEquals(comment, comment);
    Assertions.assertNotEquals(comment, same);
    Assertions.assertNotEquals(comment, null);
    Assertions.assertEquals(comment.hashCode(), comment.hashCode());
  }

  @Test
  public void favorites_are_equal_when_article_and_user_match() {
    ArticleFavorite favorite = new ArticleFavorite("article", "user");

    Assertions.assertEquals(favorite, new ArticleFavorite("article", "user"));
    Assertions.assertEquals(favorite.hashCode(), new ArticleFavorite("article", "user").hashCode());
    Assertions.assertNotEquals(favorite, new ArticleFavorite("article", "other"));
    Assertions.assertNotEquals(favorite, new ArticleFavorite("other", "user"));
    Assertions.assertNotEquals(favorite, null);
  }

  @Test
  public void follow_relations_are_equal_when_both_ends_match() {
    FollowRelation relation = new FollowRelation("user", "target");

    Assertions.assertEquals(relation, new FollowRelation("user", "target"));
    Assertions.assertEquals(relation.hashCode(), new FollowRelation("user", "target").hashCode());
    Assertions.assertNotEquals(relation, new FollowRelation("target", "user"));
    Assertions.assertNotEquals(relation, null);
    Assertions.assertTrue(relation.toString().contains("target"));
  }
}

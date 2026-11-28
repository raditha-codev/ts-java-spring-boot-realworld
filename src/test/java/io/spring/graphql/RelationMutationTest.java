package io.spring.graphql;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.spring.api.exception.ResourceNotFoundException;
import io.spring.application.ProfileQueryService;
import io.spring.application.data.ProfileData;
import io.spring.core.user.FollowRelation;
import io.spring.core.user.User;
import io.spring.core.user.UserRepository;
import io.spring.graphql.exception.AuthenticationException;
import io.spring.graphql.types.ProfilePayload;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

public class RelationMutationTest {
  private UserRepository userRepository;
  private ProfileQueryService profileQueryService;
  private RelationMutation relationMutation;
  private User user;
  private User target;

  @BeforeEach
  public void setUp() {
    userRepository = Mockito.mock(UserRepository.class);
    profileQueryService = Mockito.mock(ProfileQueryService.class);
    relationMutation = new RelationMutation(userRepository, profileQueryService);
    user = new User("john@jacob.com", "johnjacob", "123", "", "");
    target = new User("target@b.com", "target", "123", "target bio", "target image");
    when(userRepository.findByUsername(eq("target"))).thenReturn(Optional.of(target));
  }

  @AfterEach
  public void tearDown() {
    GraphQLTestSupport.clear();
  }

  @Test
  public void should_follow_user() {
    GraphQLTestSupport.login(user);
    when(profileQueryService.findByUsername(eq("target"), eq(user)))
        .thenReturn(
            Optional.of(
                new ProfileData(target.getId(), "target", "target bio", "target image", true)));

    ProfilePayload payload = relationMutation.follow("target");

    ArgumentCaptor<FollowRelation> relation = ArgumentCaptor.forClass(FollowRelation.class);
    verify(userRepository).saveRelation(relation.capture());
    Assertions.assertEquals(user.getId(), relation.getValue().getUserId());
    Assertions.assertEquals(target.getId(), relation.getValue().getTargetId());
    Assertions.assertEquals("target", payload.getProfile().getUsername());
    Assertions.assertEquals("target bio", payload.getProfile().getBio());
    Assertions.assertTrue(payload.getProfile().getFollowing());
  }

  @Test
  public void should_reject_follow_of_unknown_user() {
    GraphQLTestSupport.login(user);
    when(userRepository.findByUsername(eq("unknown"))).thenReturn(Optional.empty());

    Assertions.assertThrows(
        ResourceNotFoundException.class, () -> relationMutation.follow("unknown"));
    verify(userRepository, never()).saveRelation(any());
  }

  @Test
  public void should_reject_follow_without_login() {
    GraphQLTestSupport.anonymous();

    Assertions.assertThrows(AuthenticationException.class, () -> relationMutation.follow("target"));
  }

  @Test
  public void should_unfollow_user() {
    GraphQLTestSupport.login(user);
    FollowRelation relation = new FollowRelation(user.getId(), target.getId());
    when(userRepository.findRelation(eq(user.getId()), eq(target.getId())))
        .thenReturn(Optional.of(relation));
    when(profileQueryService.findByUsername(eq("target"), eq(user)))
        .thenReturn(
            Optional.of(
                new ProfileData(target.getId(), "target", "target bio", "target image", false)));

    ProfilePayload payload = relationMutation.unfollow("target");

    verify(userRepository).removeRelation(eq(relation));
    Assertions.assertFalse(payload.getProfile().getFollowing());
  }

  @Test
  public void should_reject_unfollow_when_not_following() {
    GraphQLTestSupport.login(user);
    when(userRepository.findRelation(eq(user.getId()), eq(target.getId())))
        .thenReturn(Optional.empty());

    Assertions.assertThrows(
        ResourceNotFoundException.class, () -> relationMutation.unfollow("target"));
    verify(userRepository, never()).removeRelation(any());
  }
}

package com.nest.service;

import com.nest.common.BaseContext;
import com.nest.entity.review.Review;
import com.nest.entity.review.ReviewComment;
import com.nest.entity.review.ReviewCommentLike;
import com.nest.entity.review.ReviewLike;
import com.nest.mapper.HouseMapper;
import com.nest.mapper.LandlordMapper;
import com.nest.order.mapper.RentOrderMapper;
import com.nest.mapper.ReviewCommentLikeMapper;
import com.nest.mapper.ReviewCommentMapper;
import com.nest.mapper.ReviewLikeMapper;
import com.nest.mapper.ReviewMapper;
import com.nest.mapper.TenantMapper;
import com.nest.service.impl.ReviewServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 取消点赞的并发幂等：只有真正删掉点赞记录的那次请求才扣减计数。 */
@ExtendWith(MockitoExtension.class)
class ReviewLikeIdempotencyTest {

    private static final Long USER_ID = 7L;
    private static final String USER_TYPE = "tenant";
    private static final Long REVIEW_ID = 100L;
    private static final Long COMMENT_ID = 200L;

    @Mock
    private ReviewMapper reviewMapper;
    @Mock
    private ReviewCommentMapper reviewCommentMapper;
    @Mock
    private ReviewCommentLikeMapper reviewCommentLikeMapper;
    @Mock
    private ReviewLikeMapper reviewLikeMapper;
    @Mock
    private HouseMapper houseMapper;
    @Mock
    private TenantMapper tenantMapper;
    @Mock
    private LandlordMapper landlordMapper;
    @Mock
    private RentOrderMapper rentOrderMapper;

    @InjectMocks
    private ReviewServiceImpl reviewService;

    @BeforeEach
    void setUp() {
        BaseContext.setCurrentId(USER_ID);
        BaseContext.setCurrentType(USER_TYPE);
    }

    @AfterEach
    void tearDown() {
        BaseContext.remove();
    }

    private ReviewLike existingReviewLike() {
        return ReviewLike.builder().reviewId(REVIEW_ID).userType(USER_TYPE).userId(USER_ID).build();
    }

    @Test
    void unlikeReview_whenDeleteRemovesNoRow_doesNotDecrementAgain() {
        when(reviewMapper.selectById(REVIEW_ID)).thenReturn(Review.builder().id(REVIEW_ID).build());
        when(reviewLikeMapper.selectByReviewAndUser(REVIEW_ID, USER_TYPE, USER_ID))
                .thenReturn(existingReviewLike());
        // 另一个并发请求已经先把这条点赞删掉了
        when(reviewLikeMapper.deleteByReviewAndUser(REVIEW_ID, USER_TYPE, USER_ID)).thenReturn(0);

        reviewService.likeReview(REVIEW_ID, false);

        verify(reviewMapper, never()).decrementLikeCount(REVIEW_ID);
    }

    @Test
    void unlikeReview_whenDeleteRemovesRow_decrementsOnce() {
        when(reviewMapper.selectById(REVIEW_ID)).thenReturn(Review.builder().id(REVIEW_ID).build());
        when(reviewLikeMapper.selectByReviewAndUser(REVIEW_ID, USER_TYPE, USER_ID))
                .thenReturn(existingReviewLike());
        when(reviewLikeMapper.deleteByReviewAndUser(REVIEW_ID, USER_TYPE, USER_ID)).thenReturn(1);

        reviewService.likeReview(REVIEW_ID, false);

        verify(reviewMapper).decrementLikeCount(REVIEW_ID);
    }

    @Test
    void unlikeComment_whenDeleteRemovesNoRow_doesNotDecrementAgain() {
        when(reviewCommentMapper.selectById(COMMENT_ID)).thenReturn(ReviewComment.builder().id(COMMENT_ID).build());
        when(reviewCommentLikeMapper.selectByCommentAndUser(COMMENT_ID, USER_TYPE, USER_ID))
                .thenReturn(ReviewCommentLike.builder().commentId(COMMENT_ID).userType(USER_TYPE).userId(USER_ID).build());
        when(reviewCommentLikeMapper.deleteByCommentAndUser(COMMENT_ID, USER_TYPE, USER_ID)).thenReturn(0);

        reviewService.likeComment(COMMENT_ID, false);

        verify(reviewCommentMapper, never()).decrementLikeCount(COMMENT_ID);
    }

    @Test
    void unlikeComment_whenDeleteRemovesRow_decrementsOnce() {
        when(reviewCommentMapper.selectById(COMMENT_ID)).thenReturn(ReviewComment.builder().id(COMMENT_ID).build());
        when(reviewCommentLikeMapper.selectByCommentAndUser(COMMENT_ID, USER_TYPE, USER_ID))
                .thenReturn(ReviewCommentLike.builder().commentId(COMMENT_ID).userType(USER_TYPE).userId(USER_ID).build());
        when(reviewCommentLikeMapper.deleteByCommentAndUser(COMMENT_ID, USER_TYPE, USER_ID)).thenReturn(1);

        reviewService.likeComment(COMMENT_ID, false);

        verify(reviewCommentMapper).decrementLikeCount(COMMENT_ID);
    }
}

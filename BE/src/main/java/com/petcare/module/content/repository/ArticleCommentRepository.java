package com.petcare.module.content.repository;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.petcare.module.content.entity.ArticleComment;
import com.petcare.module.content.entity.ArticleCommentStatus;

import jakarta.persistence.LockModeType;

public interface ArticleCommentRepository extends JpaRepository<ArticleComment, Long> {

    Page<ArticleComment> findByArticleIdAndStatus(Long articleId, ArticleCommentStatus status, Pageable pageable);

    long countByCustomerIdAndCreatedAtGreaterThanEqual(Long customerId, Instant since);

    @Transactional(propagation = Propagation.MANDATORY)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM ArticleComment c WHERE c.id = :id")
    Optional<ArticleComment> findByIdForUpdate(@Param("id") Long id);
}


package com.petcare.module.content.entity;

import java.time.Instant;

import com.petcare.platform.model.TimestampedEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Bảng {@code article_comments} (V48, UC82, BR-BV-08). */
@Getter
@Entity
@Table(name = "article_comments")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ArticleComment extends TimestampedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "article_id", nullable = false, updatable = false)
    private Long articleId;

    @Column(name = "customer_id", nullable = false, updatable = false)
    private Long customerId;

    @Setter
    @Column(name = "content", nullable = false, length = 1000)
    private String content;

    @Setter
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private ArticleCommentStatus status = ArticleCommentStatus.ACTIVE;

    @Setter
    @Column(name = "edited_at")
    private Instant editedAt;

    @Setter
    @Column(name = "hidden_by")
    private Long hiddenBy;

    @Setter
    @Column(name = "hide_reason", length = 300)
    private String hideReason;

    @Setter
    @Column(name = "hidden_at")
    private Instant hiddenAt;

    public ArticleComment(Long articleId, Long customerId, String content) {
        this.articleId = articleId;
        this.customerId = customerId;
        this.content = content;
        this.status = ArticleCommentStatus.ACTIVE;
    }
}


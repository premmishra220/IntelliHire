package com.intellihire.repository;

import com.intellihire.entity.DocumentEmbedding;
import com.intellihire.entity.EmbeddingSourceType;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Spring Data JPA repository for managing stored {@link DocumentEmbedding} chunk vectors.
 */
public interface DocumentEmbeddingRepository extends JpaRepository<DocumentEmbedding, Long> {

    List<DocumentEmbedding> findBySourceTypeAndSourceIdOrderByChunkIndexAsc(
            EmbeddingSourceType sourceType,
            Long sourceId
    );

    List<DocumentEmbedding> findByCandidateIdOrderBySourceIdAscChunkIndexAsc(Long candidateId);

    boolean existsBySourceTypeAndSourceId(EmbeddingSourceType sourceType, Long sourceId);

    long countBySourceTypeAndSourceId(EmbeddingSourceType sourceType, Long sourceId);

    @Modifying
    @Query("DELETE FROM DocumentEmbedding de WHERE de.sourceType = :sourceType AND de.sourceId = :sourceId")
    int deleteBySourceTypeAndSourceId(
            @Param("sourceType") EmbeddingSourceType sourceType,
            @Param("sourceId") Long sourceId
    );

    @Modifying
    @Query("""
            UPDATE DocumentEmbedding de
            SET de.candidateId = :candidateId
            WHERE de.sourceType = :sourceType AND de.sourceId = :sourceId
            """)
    int updateCandidateIdBySource(
            @Param("sourceType") EmbeddingSourceType sourceType,
            @Param("sourceId") Long sourceId,
            @Param("candidateId") Long candidateId
    );
}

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

    List<DocumentEmbedding> findBySourceTypeOrderBySourceIdAscChunkIndexAsc(EmbeddingSourceType sourceType);

    List<DocumentEmbedding> findBySourceTypeAndCandidateIdOrderBySourceIdAscChunkIndexAsc(
            EmbeddingSourceType sourceType,
            Long candidateId
    );

    @Query("""
            SELECT de FROM DocumentEmbedding de
            WHERE de.sourceType = com.intellihire.entity.EmbeddingSourceType.RESUME
              AND de.sourceId IN (
                  SELECT r.id FROM Resume r
                  LEFT JOIN r.candidate c
                  LEFT JOIN c.user cu
                  WHERE cu.id = :userId OR LOWER(COALESCE(r.email, '')) = LOWER(:email)
              )
            ORDER BY de.sourceId ASC, de.chunkIndex ASC
            """)
    List<DocumentEmbedding> findResumeEmbeddingsOwnedByUser(
            @Param("userId") Long userId,
            @Param("email") String email
    );

    @Query("""
            SELECT de FROM DocumentEmbedding de
            WHERE de.sourceType = com.intellihire.entity.EmbeddingSourceType.JOB
              AND de.sourceId IN (
                  SELECT j.id FROM JobDescription j
                  WHERE j.active = true
              )
            ORDER BY de.sourceId ASC, de.chunkIndex ASC
            """)
    List<DocumentEmbedding> findActiveJobEmbeddings();

    @Query("""
            SELECT de FROM DocumentEmbedding de
            WHERE de.sourceType = com.intellihire.entity.EmbeddingSourceType.JOB
              AND de.sourceId IN (
                  SELECT j.id FROM JobDescription j
                  WHERE j.recruiter.id = :recruiterId
              )
            ORDER BY de.sourceId ASC, de.chunkIndex ASC
            """)
    List<DocumentEmbedding> findJobEmbeddingsByRecruiterId(@Param("recruiterId") Long recruiterId);

    List<DocumentEmbedding> findByCandidateIdOrderBySourceIdAscChunkIndexAsc(Long candidateId);

    boolean existsBySourceTypeAndSourceId(EmbeddingSourceType sourceType, Long sourceId);

    long countBySourceType(EmbeddingSourceType sourceType);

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

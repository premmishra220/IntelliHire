package com.intellihire.repository;

import com.intellihire.entity.AssistantConversationMessage;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data JPA repository for bounded per-user RAG assistant conversation turns.
 */
public interface AssistantConversationMessageRepository extends JpaRepository<AssistantConversationMessage, Long> {

    boolean existsByConversationIdAndUserIdNot(String conversationId, Long userId);

    List<AssistantConversationMessage> findByConversationIdAndUserIdOrderByCreatedAtDescIdDesc(
            String conversationId,
            Long userId,
            Pageable pageable
    );

    List<AssistantConversationMessage> findByUserId(Long userId);

    void deleteByUserId(Long userId);
}

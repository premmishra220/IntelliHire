package com.intellihire.controller;

import com.intellihire.config.OpenApiConfig;
import com.intellihire.dto.AssistantChatRequestDTO;
import com.intellihire.dto.AssistantChatResponseDTO;
import com.intellihire.dto.AssistantHealthResponseDTO;
import com.intellihire.dto.AssistantSearchRequestDTO;
import com.intellihire.dto.AssistantSearchResponseDTO;
import com.intellihire.exception.GlobalExceptionHandler;
import com.intellihire.service.RagAssistantService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller exposing IntelliHire's RAG-based AI Recruitment Assistant endpoints.
 * Enforces authentication and delegates role-scoped retrieval + Llama 3.2 grounding to {@link RagAssistantService}.
 */
@RestController
@RequestMapping("/api/assistant")
@Tag(
        name = "AI Recruitment Assistant (RAG)",
        description = "Retrieval-Augmented Generation assistant answering recruitment questions from authorized resume/job embeddings via Ollama (Llama 3.2 & nomic-embed-text)."
)
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class AssistantController {

    private final RagAssistantService ragAssistantService;

    public AssistantController(RagAssistantService ragAssistantService) {
        this.ragAssistantService = ragAssistantService;
    }

    /**
     * Answers a natural-language recruitment question strictly using authorized retrieved document context.
     */
    @Operation(
            summary = "Ask the RAG Recruitment Assistant",
            description = "Embeds the question, retrieves Top-K authorized resume/job chunks, isolates untrusted text against prompt injection, "
                    + "and asks Llama 3.2 to answer strictly from verified context with source citations. "
                    + "Candidates access only their own resumes; recruiters access their own jobs and eligible candidate resumes; admins access platform-wide context."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Grounded answer generated with source references",
                    content = @Content(schema = @Schema(implementation = AssistantChatResponseDTO.class))),
            @ApiResponse(responseCode = "400", description = "Empty question, excessive length, or invalid topK/minSimilarity",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Unauthorized access to restricted candidate, job, or conversation resources"),
            @ApiResponse(responseCode = "404", description = "Referenced resume, candidate, or job ID not found"),
            @ApiResponse(responseCode = "500", description = "Ollama chat/embedding service unavailable or returned invalid output",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class)))
    })
    @PostMapping("/chat")
    public ResponseEntity<AssistantChatResponseDTO> chat(
            @Valid @RequestBody AssistantChatRequestDTO request,
            Authentication authentication
    ) {
        return ResponseEntity.ok(ragAssistantService.chat(authentication.getName(), request));
    }

    /**
     * Performs direct semantic context retrieval across authorized recruitment chunks without calling Llama 3.2.
     */
    @Operation(
            summary = "Retrieve authorized RAG context chunks",
            description = "Retrieves and deduplicates Top-K semantic chunks matching the query while enforcing role-based ownership rules, without invoking chat generation."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Authorized context chunks retrieved",
                    content = @Content(schema = @Schema(implementation = AssistantSearchResponseDTO.class))),
            @ApiResponse(responseCode = "400", description = "Empty query or invalid parameters"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Unauthorized access to filtered candidate or job data"),
            @ApiResponse(responseCode = "404", description = "Filtered resource ID not found"),
            @ApiResponse(responseCode = "500", description = "Ollama embedding service unavailable")
    })
    @PostMapping("/search")
    public ResponseEntity<AssistantSearchResponseDTO> search(
            @Valid @RequestBody AssistantSearchRequestDTO request,
            Authentication authentication
    ) {
        return ResponseEntity.ok(ragAssistantService.search(authentication.getName(), request));
    }

    /**
     * Reports configured AI model names and vector index readiness counts.
     */
    @Operation(
            summary = "Check RAG assistant configuration and vector index readiness",
            description = "Returns configured chat/embedding models, indexed chunk counts, and conversation support status without exposing secrets or raw vectors."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Assistant health summary returned",
                    content = @Content(schema = @Schema(implementation = AssistantHealthResponseDTO.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required")
    })
    @GetMapping("/health")
    public ResponseEntity<AssistantHealthResponseDTO> health() {
        return ResponseEntity.ok(ragAssistantService.getHealth());
    }
}

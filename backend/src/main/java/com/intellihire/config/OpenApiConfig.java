package com.intellihire.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.tags.Tag;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI 3 / Swagger UI configuration for the IntelliHire backend platform.
 */
@Configuration
public class OpenApiConfig {

    public static final String BEARER_AUTH_SCHEME = "bearerAuth";

    @Bean
    public OpenAPI intelliHireOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("IntelliHire – AI Powered Recruitment Platform")
                        .version("1.0.0")
                        .description(
                                "REST API documentation for IntelliHire: JWT-secured candidate, recruiter, and admin workflows, "
                                        + "PDF/DOCX resume ingestion, Ollama AI resume analysis, deterministic & semantic job matching, "
                                        + "application lifecycle management, and role-based recruitment dashboards."
                        )
                        .contact(new Contact()
                                .name("IntelliHire Backend Engineering")
                                .url("https://github.com/premmishra220/IntelliHire"))
                        .license(new License().name("Apache 2.0")))
                .components(new Components()
                        .addSecuritySchemes(
                                BEARER_AUTH_SCHEME,
                                new SecurityScheme()
                                        .name(BEARER_AUTH_SCHEME)
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .bearerFormat("JWT")
                                        .description("Authenticate via POST /api/auth/login and paste the returned accessToken here.")
                        ))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_AUTH_SCHEME))
                .tags(List.of(
                        new Tag().name("Authentication").description("User registration, JWT login/logout, profile lookup, and password reset."),
                        new Tag().name("Resume Management").description("PDF/DOCX resume upload, text extraction, and persistence."),
                        new Tag().name("AI Resume Analysis").description("Ollama LLM structured resume summarization, skills extraction, and recommendations."),
                        new Tag().name("AI Interview Questions").description("Grounded Ollama (Llama 3.2) interview question generation for resumes and job postings with persistent rubric history."),
                        new Tag().name("Document Embeddings").description("Metadata-only synchronization and status endpoints for chunked resume/job embeddings. Raw vectors are never exposed via HTTP APIs."),
                        new Tag().name("Vector Similarity Search").description("Cosine similarity natural-language search over chunked MySQL binary document embeddings (nomic-embed-text). Raw vectors are never exposed."),
                        new Tag().name("AI Recruitment Assistant (RAG)").description("Retrieval-Augmented Generation assistant answering recruitment questions from authorized resume/job embeddings via Ollama (Llama 3.2 & nomic-embed-text)."),
                        new Tag().name("Job Management").description("Job description creation, updates, deletion, and keyword/company search."),
                        new Tag().name("Resume Matching").description("Deterministic case-insensitive, word-boundary Java skill matching."),
                        new Tag().name("Semantic AI Matching").description("Evidence-grounded Ollama semantic compatibility scoring and gap analysis."),
                        new Tag().name("Candidate Management").description("Candidate profile CRUD, email/name/skill search, and resume linking."),
                        new Tag().name("Job Applications").description("Application submission and recruiter status workflow transitions."),
                        new Tag().name("Candidate Dashboard").description("Authenticated candidate self-service profile, applications, resumes, and stats."),
                        new Tag().name("Recruiter Management").description("Authenticated recruiter company profile and recruiter-scoped data."),
                        new Tag().name("Recruiter Dashboard").description("Recruiter job lifecycle management, applicant review, and recruitment statistics."),
                        new Tag().name("Candidate Ranking").description("Transparent candidate ranking for job postings combining skill matching, optional semantic AI matching, experience alignment, and application status."),
                        new Tag().name("Admin Management").description("Administrator platform analytics, user governance, job monitoring, and oversight."),
                        new Tag().name("Audit Trail").description("Immutable platform activity and security audit logs restricted to ADMIN role.")
                ));
    }
}

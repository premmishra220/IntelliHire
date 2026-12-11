package com.intellihire.config;

import static org.assertj.core.api.Assertions.assertThat;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.tags.Tag;
import org.junit.jupiter.api.Test;

class OpenApiConfigTest {

    @Test
    void intelliHireOpenAPI_configuresMetadataJwtSecurityAndAllTags() {
        OpenApiConfig config = new OpenApiConfig();
        OpenAPI openApi = config.intelliHireOpenAPI();

        assertThat(openApi.getInfo().getTitle()).isEqualTo("IntelliHire – AI Powered Recruitment Platform");
        assertThat(openApi.getInfo().getVersion()).isEqualTo("1.0.0");
        assertThat(openApi.getInfo().getDescription()).contains("IntelliHire");

        SecurityScheme scheme = openApi.getComponents().getSecuritySchemes().get(OpenApiConfig.BEARER_AUTH_SCHEME);
        assertThat(scheme).isNotNull();
        assertThat(scheme.getType()).isEqualTo(SecurityScheme.Type.HTTP);
        assertThat(scheme.getScheme()).isEqualTo("bearer");
        assertThat(scheme.getBearerFormat()).isEqualTo("JWT");
        assertThat(openApi.getSecurity()).isNotEmpty();

        assertThat(openApi.getTags())
                .extracting(Tag::getName)
                .containsExactly(
                        "Authentication",
                        "Resume Management",
                        "AI Resume Analysis",
                        "AI Interview Questions",
                        "Document Embeddings",
                        "Vector Similarity Search",
                        "AI Recruitment Assistant (RAG)",
                        "Job Management",
                        "Resume Matching",
                        "Semantic AI Matching",
                        "Candidate Management",
                        "Job Applications",
                        "Candidate Dashboard",
                        "Recruiter Management",
                        "Recruiter Dashboard",
                        "Candidate Ranking",
                        "Admin Management",
                        "Audit Trail"
                );
    }
}

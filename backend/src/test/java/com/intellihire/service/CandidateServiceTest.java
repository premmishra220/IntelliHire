package com.intellihire.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.intellihire.dto.CandidateRequestDTO;
import com.intellihire.dto.CandidateResponseDTO;
import com.intellihire.dto.ResumeSummaryDTO;
import com.intellihire.entity.Candidate;
import com.intellihire.entity.Resume;
import com.intellihire.entity.Role;
import com.intellihire.entity.User;
import com.intellihire.repository.CandidateRepository;
import com.intellihire.repository.ResumeRepository;
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

class CandidateServiceTest {

    private CandidateRepository candidateRepository;
    private ResumeRepository resumeRepository;
    private CandidateService candidateService;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        candidateRepository = mock(CandidateRepository.class);
        resumeRepository = mock(ResumeRepository.class);
        candidateService = new CandidateService(candidateRepository, resumeRepository);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createCandidate_normalizesFieldsAndPersists() {
        CandidateRequestDTO request = new CandidateRequestDTO(
                "  Prem Mishra  ",
                "  PREM.Mishra@Example.com ",
                " +91 9876543210 ",
                " Pune ",
                " 1 year ",
                " Backend Developer ",
                " B.Tech CSE "
        );

        when(candidateRepository.existsByEmailIgnoreCase("prem.mishra@example.com")).thenReturn(false);
        when(candidateRepository.save(any(Candidate.class))).thenAnswer(inv -> {
            Candidate saved = inv.getArgument(0);
            saved.setId(1L);
            saved.setCreatedAt(LocalDateTime.of(2026, 12, 10, 21, 0));
            return saved;
        });

        CandidateResponseDTO response = candidateService.createCandidate(request);

        assertThat(response.getId()).isEqualTo(1L);
        assertThat(response.getFullName()).isEqualTo("Prem Mishra");
        assertThat(response.getEmail()).isEqualTo("prem.mishra@example.com");
        assertThat(response.getPhone()).isEqualTo("+91 9876543210");
        assertThat(response.getLocation()).isEqualTo("Pune");
        assertThat(response.getExperience()).isEqualTo("1 year");
        assertThat(response.getCurrentDesignation()).isEqualTo("Backend Developer");
        assertThat(response.getEducation()).isEqualTo("B.Tech CSE");
        assertThat(response.getResumes()).isEmpty();
        verify(candidateRepository).save(any(Candidate.class));
    }

    @Test
    void createCandidate_rejectsDuplicateEmail() {
        CandidateRequestDTO request = new CandidateRequestDTO(
                "Prem Mishra", "prem@example.com", null, null, null, null, null
        );
        when(candidateRepository.existsByEmailIgnoreCase("prem@example.com")).thenReturn(true);

        assertThatThrownBy(() -> candidateService.createCandidate(request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("already exists");

        verify(candidateRepository, never()).save(any());
    }

    @Test
    void getCandidateById_andGetAll_includeLinkedResumeSummaries() {
        Candidate candidate = sampleCandidate(1L, "Prem Mishra", "prem@example.com");
        Resume resume = sampleResume(6L, "Prem_Resume.pdf", "Java, Spring Boot, MySQL", candidate);

        when(candidateRepository.findById(1L)).thenReturn(Optional.of(candidate));
        when(candidateRepository.findAll()).thenReturn(List.of(candidate));
        when(resumeRepository.findByCandidateId(1L)).thenReturn(List.of(resume));

        CandidateResponseDTO byId = candidateService.getCandidateById(1L);
        List<CandidateResponseDTO> all = candidateService.getAllCandidates();

        assertThat(byId.getResumes()).hasSize(1);
        assertThat(byId.getResumes().get(0).getOriginalFileName()).isEqualTo("Prem_Resume.pdf");
        assertThat(byId.getResumes().get(0).isTextExtracted()).isTrue();
        assertThat(all).hasSize(1);
    }

    @Test
    void getCandidateById_rejectsInvalidOrMissingId() {
        assertThatThrownBy(() -> candidateService.getCandidateById(0L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("positive");
        verifyNoInteractions(candidateRepository);

        when(candidateRepository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> candidateService.getCandidateById(99L))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessageContaining("99");
    }

    @Test
    void updateCandidate_updatesProfileAndRejectsConflictingEmail() {
        Candidate existing = sampleCandidate(1L, "Old Name", "old@example.com");
        CandidateRequestDTO update = new CandidateRequestDTO(
                "New Name", "new@example.com", "9999999999", "Bengaluru", "2 years", "Java Engineer", "B.E."
        );

        when(candidateRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(candidateRepository.existsByEmailIgnoreCaseAndIdNot("new@example.com", 1L)).thenReturn(false);
        when(candidateRepository.save(any(Candidate.class))).thenAnswer(inv -> inv.getArgument(0));
        when(resumeRepository.findByCandidateId(1L)).thenReturn(List.of());

        CandidateResponseDTO updated = candidateService.updateCandidate(1L, update);

        assertThat(updated.getFullName()).isEqualTo("New Name");
        assertThat(updated.getEmail()).isEqualTo("new@example.com");
        assertThat(updated.getLocation()).isEqualTo("Bengaluru");

        when(candidateRepository.existsByEmailIgnoreCaseAndIdNot("taken@example.com", 1L)).thenReturn(true);
        CandidateRequestDTO conflicting = new CandidateRequestDTO(
                "New Name", "taken@example.com", null, null, null, null, null
        );
        assertThatThrownBy(() -> candidateService.updateCandidate(1L, conflicting))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("already exists");
    }

    @Test
    void deleteCandidate_unlinksResumesBeforeDeletingCandidate() {
        Candidate existing = sampleCandidate(1L, "Prem Mishra", "prem@example.com");
        Resume linkedResume = sampleResume(6L, "cv.pdf", "Java", existing);

        when(candidateRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(resumeRepository.findByCandidateId(1L)).thenReturn(List.of(linkedResume));

        candidateService.deleteCandidate(1L);

        assertThat(linkedResume.getCandidate()).isNull();
        verify(resumeRepository).save(linkedResume);
        verify(candidateRepository).delete(existing);
    }

    @Test
    void searchByNameAndEmail_returnMatchingCandidates() {
        Candidate candidate = sampleCandidate(1L, "Prem Mishra", "prem@example.com");
        when(candidateRepository.findByFullNameContainingIgnoreCase("Prem")).thenReturn(List.of(candidate));
        when(candidateRepository.findByEmailIgnoreCase("prem@example.com")).thenReturn(Optional.of(candidate));
        when(resumeRepository.findByCandidateId(1L)).thenReturn(List.of());

        assertThat(candidateService.searchByName("  Prem  ")).hasSize(1);
        assertThat(candidateService.searchByEmail("  PREM@example.com ")).extracting(CandidateResponseDTO::getId)
                .isEqualTo(1L);

        when(candidateRepository.findByEmailIgnoreCase("missing@example.com")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> candidateService.searchByEmail("missing@example.com"))
                .isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    void searchBySkill_searchesLinkedResumeTextWithBoundaryAccuracy() {
        Candidate javaCandidate = sampleCandidate(1L, "Prem Mishra", "prem@example.com");
        Resume javaResume = sampleResume(6L, "prem.pdf", "Built services with Java 21, Spring Boot, MySQL.", javaCandidate);

        Candidate jsCandidate = sampleCandidate(2L, "Alex Frontend", "alex@example.com");
        Resume jsResume = sampleResume(7L, "alex.pdf", "Frontend developer using JavaScript and React.", jsCandidate);

        when(candidateRepository.searchBySkillInResumes("java"))
                .thenReturn(List.of(javaCandidate, jsCandidate));
        when(resumeRepository.findByCandidateId(1L)).thenReturn(List.of(javaResume));
        when(resumeRepository.findByCandidateId(2L)).thenReturn(List.of(jsResume));

        List<CandidateResponseDTO> matches = candidateService.searchBySkill("  Java ");

        assertThat(matches).hasSize(1);
        assertThat(matches.get(0).getFullName()).isEqualTo("Prem Mishra");
    }

    @Test
    void linkResumeToCandidate_preventsDuplicateAndCrossCandidateAssociations() {
        Candidate candidate1 = sampleCandidate(1L, "Prem Mishra", "prem@example.com");
        Candidate candidate2 = sampleCandidate(2L, "Other User", "other@example.com");
        Resume unlinkedResume = sampleResume(10L, "cv.pdf", "Java", null);

        when(candidateRepository.findById(1L)).thenReturn(Optional.of(candidate1));
        when(resumeRepository.findById(10L)).thenReturn(Optional.of(unlinkedResume));
        when(resumeRepository.save(unlinkedResume)).thenReturn(unlinkedResume);
        when(resumeRepository.findByCandidateId(1L)).thenReturn(List.of(unlinkedResume));

        CandidateResponseDTO linked = candidateService.linkResumeToCandidate(1L, 10L);

        assertThat(unlinkedResume.getCandidate()).isEqualTo(candidate1);
        assertThat(linked.getResumes()).hasSize(1);

        // Duplicate link to the same candidate
        assertThatThrownBy(() -> candidateService.linkResumeToCandidate(1L, 10L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("already linked to candidate id 1");

        // Conflicting link to another candidate
        when(candidateRepository.findById(2L)).thenReturn(Optional.of(candidate2));
        assertThatThrownBy(() -> candidateService.linkResumeToCandidate(2L, 10L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("already linked to another candidate");
    }

    @Test
    void getResumesForCandidate_andUnlinkResume_workSafely() {
        Candidate candidate = sampleCandidate(1L, "Prem Mishra", "prem@example.com");
        Resume linkedResume = sampleResume(10L, "cv.pdf", "Java", candidate);
        Resume unlinkedResume = sampleResume(11L, "other.pdf", "Python", null);

        when(candidateRepository.findById(1L)).thenReturn(Optional.of(candidate));
        when(resumeRepository.findByCandidateId(1L)).thenReturn(List.of(linkedResume));
        when(resumeRepository.findById(10L)).thenReturn(Optional.of(linkedResume));
        when(resumeRepository.findById(11L)).thenReturn(Optional.of(unlinkedResume));

        List<ResumeSummaryDTO> summaries = candidateService.getResumesForCandidate(1L);
        assertThat(summaries).hasSize(1);
        assertThat(summaries.get(0).getId()).isEqualTo(10L);

        candidateService.unlinkResumeFromCandidate(1L, 10L);
        assertThat(linkedResume.getCandidate()).isNull();
        verify(resumeRepository).save(linkedResume);

        assertThatThrownBy(() -> candidateService.unlinkResumeFromCandidate(1L, 11L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not linked");
    }

    @Test
    void candidateRole_cannotAccessAnotherCandidatesProfileOrResumes() {
        User ownerUser = new User("Prem", "prem@example.com", "hash", Role.CANDIDATE);
        Candidate otherCandidate = sampleCandidate(1L, "Prem", "prem@example.com");
        otherCandidate.setUser(ownerUser);

        when(candidateRepository.findById(1L)).thenReturn(Optional.of(otherCandidate));

        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "intruder@example.com", null, List.of(new SimpleGrantedAuthority("ROLE_CANDIDATE"))
        ));

        assertThatThrownBy(() -> candidateService.getCandidateById(1L))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> candidateService.getResumesForCandidate(1L))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void candidateRole_cannotLinkUnlinkedResumeBelongingToAnotherEmail() {
        User ownerUser = new User("Intruder", "intruder@example.com", "hash", Role.CANDIDATE);
        Candidate callerCandidate = sampleCandidate(2L, "Intruder", "intruder@example.com");
        callerCandidate.setUser(ownerUser);

        Resume victimUnlinkedResume = sampleResume(88L, "victim.pdf", "Java", null);
        victimUnlinkedResume.setEmail("victim@example.com");

        when(candidateRepository.findById(2L)).thenReturn(Optional.of(callerCandidate));
        when(resumeRepository.findById(88L)).thenReturn(Optional.of(victimUnlinkedResume));

        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "intruder@example.com", null, List.of(new SimpleGrantedAuthority("ROLE_CANDIDATE"))
        ));

        assertThatThrownBy(() -> candidateService.linkResumeToCandidate(2L, 88L))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("permission");
    }

    private Candidate sampleCandidate(Long id, String fullName, String email) {
        Candidate candidate = new Candidate(
                fullName,
                email,
                "+91 9876543210",
                "Pune",
                "1 year",
                "Java Backend Developer",
                "B.Tech CSE"
        );
        candidate.setId(id);
        candidate.setCreatedAt(LocalDateTime.of(2026, 12, 10, 21, 0));
        return candidate;
    }

    private Resume sampleResume(Long id, String fileName, String extractedText, Candidate owner) {
        Resume resume = new Resume(
                owner != null ? owner.getFullName() : "Candidate",
                owner != null ? owner.getEmail() : "candidate@example.com",
                fileName,
                "stored-" + id + ".pdf",
                "application/pdf",
                2048L
        );
        resume.setId(id);
        resume.setExtractedText(extractedText);
        resume.setUploadedAt(LocalDateTime.of(2026, 12, 10, 20, 0));
        resume.setCandidate(owner);
        return resume;
    }
}

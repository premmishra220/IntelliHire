package com.intellihire.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;

/**
 * Individual persisted interview question belonging to an {@link InterviewQuestionSet}.
 */
@Entity
@Table(name = "interview_questions")
public class InterviewQuestion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "question_set_id", nullable = false)
    private InterviewQuestionSet questionSet;

    @Column(name = "question_order", nullable = false)
    private int questionOrder;

    @Column(name = "question_text", nullable = false, columnDefinition = "TEXT")
    private String questionText;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 30)
    private QuestionCategory category;

    @Enumerated(EnumType.STRING)
    @Column(name = "difficulty", nullable = false, length = 20)
    private QuestionDifficulty difficulty;

    @Column(name = "related_skill", length = 150)
    private String relatedSkill;

    @Column(name = "why_generated", nullable = false, columnDefinition = "TEXT")
    private String whyGenerated;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            name = "interview_question_expected_points",
            joinColumns = @JoinColumn(name = "question_id")
    )
    @OrderColumn(name = "point_order")
    @Column(name = "point_text", nullable = false, columnDefinition = "TEXT")
    private List<String> expectedAnswerPoints = new ArrayList<>();

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            name = "interview_question_evaluation_criteria",
            joinColumns = @JoinColumn(name = "question_id")
    )
    @OrderColumn(name = "criterion_order")
    @Column(name = "criterion_text", nullable = false, columnDefinition = "TEXT")
    private List<String> evaluationCriteria = new ArrayList<>();

    public InterviewQuestion() {
    }

    public InterviewQuestion(
            int questionOrder,
            String questionText,
            QuestionCategory category,
            QuestionDifficulty difficulty,
            String relatedSkill,
            String whyGenerated,
            List<String> expectedAnswerPoints,
            List<String> evaluationCriteria
    ) {
        this.questionOrder = questionOrder;
        this.questionText = questionText;
        this.category = category;
        this.difficulty = difficulty;
        this.relatedSkill = relatedSkill;
        this.whyGenerated = whyGenerated;
        this.expectedAnswerPoints = expectedAnswerPoints == null
                ? new ArrayList<>()
                : new ArrayList<>(expectedAnswerPoints);
        this.evaluationCriteria = evaluationCriteria == null
                ? new ArrayList<>()
                : new ArrayList<>(evaluationCriteria);
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public InterviewQuestionSet getQuestionSet() {
        return questionSet;
    }

    public void setQuestionSet(InterviewQuestionSet questionSet) {
        this.questionSet = questionSet;
    }

    public int getQuestionOrder() {
        return questionOrder;
    }

    public void setQuestionOrder(int questionOrder) {
        this.questionOrder = questionOrder;
    }

    public String getQuestionText() {
        return questionText;
    }

    public void setQuestionText(String questionText) {
        this.questionText = questionText;
    }

    public QuestionCategory getCategory() {
        return category;
    }

    public void setCategory(QuestionCategory category) {
        this.category = category;
    }

    public QuestionDifficulty getDifficulty() {
        return difficulty;
    }

    public void setDifficulty(QuestionDifficulty difficulty) {
        this.difficulty = difficulty;
    }

    public String getRelatedSkill() {
        return relatedSkill;
    }

    public void setRelatedSkill(String relatedSkill) {
        this.relatedSkill = relatedSkill;
    }

    public String getWhyGenerated() {
        return whyGenerated;
    }

    public void setWhyGenerated(String whyGenerated) {
        this.whyGenerated = whyGenerated;
    }

    public List<String> getExpectedAnswerPoints() {
        return expectedAnswerPoints;
    }

    public void setExpectedAnswerPoints(List<String> expectedAnswerPoints) {
        this.expectedAnswerPoints = expectedAnswerPoints == null
                ? new ArrayList<>()
                : new ArrayList<>(expectedAnswerPoints);
    }

    public List<String> getEvaluationCriteria() {
        return evaluationCriteria;
    }

    public void setEvaluationCriteria(List<String> evaluationCriteria) {
        this.evaluationCriteria = evaluationCriteria == null
                ? new ArrayList<>()
                : new ArrayList<>(evaluationCriteria);
    }
}

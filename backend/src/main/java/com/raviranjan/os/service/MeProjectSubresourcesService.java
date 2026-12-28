package com.raviranjan.os.service;

import com.raviranjan.os.domain.entity.Project;
import com.raviranjan.os.domain.entity.ProjectChangelog;
import com.raviranjan.os.domain.entity.ProjectDecision;
import com.raviranjan.os.domain.entity.ProjectMilestone;
import com.raviranjan.os.domain.entity.ProjectTask;
import com.raviranjan.os.domain.enums.DecisionStatus;
import com.raviranjan.os.domain.enums.MilestoneStatus;
import com.raviranjan.os.domain.enums.TaskPriority;
import com.raviranjan.os.domain.enums.TaskStatus;
import com.raviranjan.os.dto.project.ChangelogDto;
import com.raviranjan.os.dto.project.DecisionDto;
import com.raviranjan.os.dto.project.MilestoneDto;
import com.raviranjan.os.dto.project.TaskDto;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.repository.ProjectChangelogRepository;
import com.raviranjan.os.repository.ProjectDecisionRepository;
import com.raviranjan.os.repository.ProjectMilestoneRepository;
import com.raviranjan.os.repository.ProjectRepository;
import com.raviranjan.os.repository.ProjectTaskRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Phase 13 owner-scoped project sub-resources:
 * {@code /api/v1/me/projects/{id}/milestones|tasks|decisions|changelog}.
 *
 * <p>The legacy entities link to their project (project_id) and the
 * project carries owner_id, so ownership is enforced in two steps:
 * the project must belong to the JWT owner (else 404), and the
 * sub-resource must belong to that project (else 404). A task's
 * milestone, when given, must belong to the same project.
 */
@Service
@Transactional
public class MeProjectSubresourcesService {

    private final ProjectRepository projectRepository;
    private final ProjectMilestoneRepository milestoneRepository;
    private final ProjectTaskRepository taskRepository;
    private final ProjectDecisionRepository decisionRepository;
    private final ProjectChangelogRepository changelogRepository;

    public MeProjectSubresourcesService(ProjectRepository projectRepository,
                                        ProjectMilestoneRepository milestoneRepository,
                                        ProjectTaskRepository taskRepository,
                                        ProjectDecisionRepository decisionRepository,
                                        ProjectChangelogRepository changelogRepository) {
        this.projectRepository = projectRepository;
        this.milestoneRepository = milestoneRepository;
        this.taskRepository = taskRepository;
        this.decisionRepository = decisionRepository;
        this.changelogRepository = changelogRepository;
    }

    // ------------------------------------------------------------ milestones

    @Transactional(readOnly = true)
    public List<MilestoneDto> listMilestones(UUID ownerId, UUID projectId) {
        ownedProject(ownerId, projectId);
        return milestoneRepository.findByProjectIdOrderByDisplayOrderAsc(projectId)
                .stream().map(MeProjectSubresourcesService::toDto).toList();
    }

    public MilestoneDto createMilestone(UUID ownerId, UUID projectId, MilestoneDto dto) {
        PortfolioContext.requireWritable(ownerId);
        Project project = ownedProject(ownerId, projectId);
        ProjectMilestone milestone = new ProjectMilestone();
        milestone.setProject(project);
        apply(milestone, dto);
        return toDto(milestoneRepository.save(milestone));
    }

    public MilestoneDto updateMilestone(UUID ownerId, UUID projectId, UUID id, MilestoneDto dto) {
        PortfolioContext.requireWritable(ownerId);
        ownedProject(ownerId, projectId);
        ProjectMilestone milestone = milestoneRepository.findByIdAndProjectId(id, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Milestone not found"));
        apply(milestone, dto);
        return toDto(milestoneRepository.save(milestone));
    }

    public void deleteMilestone(UUID ownerId, UUID projectId, UUID id) {
        PortfolioContext.requireWritable(ownerId);
        ownedProject(ownerId, projectId);
        ProjectMilestone milestone = milestoneRepository.findByIdAndProjectId(id, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Milestone not found"));
        // Detach tasks first so the FK does not block the delete.
        taskRepository.findByProjectIdOrderByDisplayOrderAsc(projectId).stream()
                .filter(t -> t.getMilestone() != null && id.equals(t.getMilestone().getId()))
                .forEach(t -> { t.setMilestone(null); taskRepository.save(t); });
        milestoneRepository.delete(milestone);
    }

    private void apply(ProjectMilestone milestone, MilestoneDto dto) {
        if (dto == null || dto.getTitle() == null || dto.getTitle().isBlank()) {
            throw new BadRequestException("Milestone title is required");
        }
        checkLength("title", dto.getTitle(), 200);
        checkLength("versionTag", dto.getVersionTag(), 50);
        milestone.setTitle(dto.getTitle().trim());
        milestone.setVersionTag(blankToNull(dto.getVersionTag()));
        milestone.setDescription(blankToNull(dto.getDescription()));
        milestone.setTargetDate(dto.getTargetDate());
        milestone.setCompletionDate(dto.getCompletionDate());
        milestone.setStatus(dto.getStatus() != null ? dto.getStatus() : MilestoneStatus.PENDING);
        milestone.setDisplayOrder(dto.getDisplayOrder());
    }

    // ------------------------------------------------------------ tasks

    @Transactional(readOnly = true)
    public List<TaskDto> listTasks(UUID ownerId, UUID projectId) {
        ownedProject(ownerId, projectId);
        return taskRepository.findByProjectIdOrderByDisplayOrderAsc(projectId)
                .stream().map(MeProjectSubresourcesService::toDto).toList();
    }

    public TaskDto createTask(UUID ownerId, UUID projectId, TaskDto dto) {
        PortfolioContext.requireWritable(ownerId);
        Project project = ownedProject(ownerId, projectId);
        ProjectTask task = new ProjectTask();
        task.setProject(project);
        apply(task, dto, projectId);
        return toDto(taskRepository.save(task));
    }

    public TaskDto updateTask(UUID ownerId, UUID projectId, UUID id, TaskDto dto) {
        PortfolioContext.requireWritable(ownerId);
        ownedProject(ownerId, projectId);
        ProjectTask task = taskRepository.findByIdAndProjectId(id, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found"));
        apply(task, dto, projectId);
        return toDto(taskRepository.save(task));
    }

    public void deleteTask(UUID ownerId, UUID projectId, UUID id) {
        PortfolioContext.requireWritable(ownerId);
        ownedProject(ownerId, projectId);
        ProjectTask task = taskRepository.findByIdAndProjectId(id, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found"));
        taskRepository.delete(task);
    }

    private void apply(ProjectTask task, TaskDto dto, UUID projectId) {
        if (dto == null || dto.getTitle() == null || dto.getTitle().isBlank()) {
            throw new BadRequestException("Task title is required");
        }
        checkLength("title", dto.getTitle(), 255);
        task.setTitle(dto.getTitle().trim());
        task.setDescription(blankToNull(dto.getDescription()));
        task.setStatus(dto.getStatus() != null ? dto.getStatus() : TaskStatus.TODO);
        task.setPriority(dto.getPriority() != null ? dto.getPriority() : TaskPriority.MEDIUM);
        task.setDisplayOrder(dto.getDisplayOrder());
        if (dto.getMilestoneId() != null) {
            ProjectMilestone milestone = milestoneRepository
                    .findByIdAndProjectId(dto.getMilestoneId(), projectId)
                    .orElseThrow(() -> new BadRequestException(
                            "milestoneId does not belong to this project"));
            task.setMilestone(milestone);
        } else {
            task.setMilestone(null);
        }
    }

    // ------------------------------------------------------------ decisions

    @Transactional(readOnly = true)
    public List<DecisionDto> listDecisions(UUID ownerId, UUID projectId) {
        ownedProject(ownerId, projectId);
        return decisionRepository.findByProjectIdOrderByDecidedAtDesc(projectId)
                .stream().map(MeProjectSubresourcesService::toDto).toList();
    }

    public DecisionDto createDecision(UUID ownerId, UUID projectId, DecisionDto dto) {
        PortfolioContext.requireWritable(ownerId);
        Project project = ownedProject(ownerId, projectId);
        ProjectDecision decision = new ProjectDecision();
        decision.setProject(project);
        apply(decision, dto);
        return toDto(decisionRepository.save(decision));
    }

    public DecisionDto updateDecision(UUID ownerId, UUID projectId, UUID id, DecisionDto dto) {
        PortfolioContext.requireWritable(ownerId);
        ownedProject(ownerId, projectId);
        ProjectDecision decision = decisionRepository.findByIdAndProjectId(id, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Decision not found"));
        apply(decision, dto);
        return toDto(decisionRepository.save(decision));
    }

    public void deleteDecision(UUID ownerId, UUID projectId, UUID id) {
        PortfolioContext.requireWritable(ownerId);
        ownedProject(ownerId, projectId);
        ProjectDecision decision = decisionRepository.findByIdAndProjectId(id, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Decision not found"));
        decisionRepository.delete(decision);
    }

    private void apply(ProjectDecision decision, DecisionDto dto) {
        if (dto == null || dto.getDecisionTitle() == null || dto.getDecisionTitle().isBlank()) {
            throw new BadRequestException("Decision title is required");
        }
        checkLength("decisionTitle", dto.getDecisionTitle(), 255);
        decision.setDecisionTitle(dto.getDecisionTitle().trim());
        decision.setProblemContext(blankToEmpty(dto.getProblemContext()));
        decision.setDecisionTaken(blankToEmpty(dto.getDecisionTaken()));
        decision.setTradeOffsConsidered(blankToEmpty(dto.getTradeOffsConsidered()));
        decision.setConsequences(blankToNull(dto.getConsequences()));
        decision.setStatus(dto.getStatus() != null ? dto.getStatus() : DecisionStatus.ACCEPTED);
        decision.setDecidedAt(dto.getDecidedAt() != null ? dto.getDecidedAt() : Instant.now());
    }

    // ------------------------------------------------------------ changelog

    @Transactional(readOnly = true)
    public List<ChangelogDto> listChangelog(UUID ownerId, UUID projectId) {
        ownedProject(ownerId, projectId);
        return changelogRepository.findByProjectIdOrderByReleasedAtDesc(projectId)
                .stream().map(MeProjectSubresourcesService::toDto).toList();
    }

    public ChangelogDto createChangelog(UUID ownerId, UUID projectId, ChangelogDto dto) {
        PortfolioContext.requireWritable(ownerId);
        Project project = ownedProject(ownerId, projectId);
        ProjectChangelog entry = new ProjectChangelog();
        entry.setProject(project);
        apply(entry, dto);
        return toDto(changelogRepository.save(entry));
    }

    public ChangelogDto updateChangelog(UUID ownerId, UUID projectId, UUID id, ChangelogDto dto) {
        PortfolioContext.requireWritable(ownerId);
        ownedProject(ownerId, projectId);
        ProjectChangelog entry = changelogRepository.findByIdAndProjectId(id, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Changelog entry not found"));
        apply(entry, dto);
        return toDto(changelogRepository.save(entry));
    }

    public void deleteChangelog(UUID ownerId, UUID projectId, UUID id) {
        PortfolioContext.requireWritable(ownerId);
        ownedProject(ownerId, projectId);
        ProjectChangelog entry = changelogRepository.findByIdAndProjectId(id, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Changelog entry not found"));
        changelogRepository.delete(entry);
    }

    private void apply(ProjectChangelog entry, ChangelogDto dto) {
        if (dto == null || dto.getVersionTag() == null || dto.getVersionTag().isBlank()) {
            throw new BadRequestException("Changelog versionTag is required");
        }
        if (dto.getReleaseSummary() == null || dto.getReleaseSummary().isBlank()) {
            throw new BadRequestException("Changelog releaseSummary is required");
        }
        checkLength("versionTag", dto.getVersionTag(), 50);
        checkLength("commitHash", dto.getCommitHash(), 100);
        entry.setVersionTag(dto.getVersionTag().trim());
        entry.setReleaseSummary(dto.getReleaseSummary().trim());
        entry.setCommitHash(blankToNull(dto.getCommitHash()));
        entry.setReleasedAt(dto.getReleasedAt() != null ? dto.getReleasedAt() : Instant.now());
    }

    // ------------------------------------------------------------ helpers

    private Project ownedProject(UUID ownerId, UUID projectId) {
        return PortfolioContext.requireInScope(ownerId,
                projectRepository.findByIdAndOwnerIdAndDeletedAtIsNull(projectId, ownerId)
                        .orElseThrow(() -> new ResourceNotFoundException("Project not found")),
                "Project");
    }

    private static MilestoneDto toDto(ProjectMilestone m) {
        MilestoneDto dto = new MilestoneDto();
        dto.setId(m.getId());
        dto.setTitle(m.getTitle());
        dto.setVersionTag(m.getVersionTag());
        dto.setDescription(m.getDescription());
        dto.setTargetDate(m.getTargetDate());
        dto.setCompletionDate(m.getCompletionDate());
        dto.setStatus(m.getStatus());
        dto.setDisplayOrder(m.getDisplayOrder());
        return dto;
    }

    private static TaskDto toDto(ProjectTask t) {
        TaskDto dto = new TaskDto();
        dto.setId(t.getId());
        dto.setMilestoneId(t.getMilestone() != null ? t.getMilestone().getId() : null);
        dto.setTitle(t.getTitle());
        dto.setDescription(t.getDescription());
        dto.setStatus(t.getStatus());
        dto.setPriority(t.getPriority());
        dto.setDisplayOrder(t.getDisplayOrder());
        return dto;
    }

    private static DecisionDto toDto(ProjectDecision d) {
        DecisionDto dto = new DecisionDto();
        dto.setId(d.getId());
        dto.setDecisionTitle(d.getDecisionTitle());
        dto.setProblemContext(d.getProblemContext());
        dto.setDecisionTaken(d.getDecisionTaken());
        dto.setTradeOffsConsidered(d.getTradeOffsConsidered());
        dto.setConsequences(d.getConsequences());
        dto.setStatus(d.getStatus());
        dto.setDecidedAt(d.getDecidedAt());
        return dto;
    }

    private static ChangelogDto toDto(ProjectChangelog c) {
        ChangelogDto dto = new ChangelogDto();
        dto.setId(c.getId());
        dto.setVersionTag(c.getVersionTag());
        dto.setReleaseSummary(c.getReleaseSummary());
        dto.setCommitHash(c.getCommitHash());
        dto.setReleasedAt(c.getReleasedAt());
        return dto;
    }

    private static void checkLength(String field, String value, int max) {
        if (value != null && value.trim().length() > max) {
            throw new BadRequestException(field + " must be at most " + max + " characters");
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String blankToEmpty(String value) {
        return value == null ? "" : value.trim();
    }
}

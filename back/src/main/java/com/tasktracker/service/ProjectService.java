package com.tasktracker.service;

import com.tasktracker.dto.ProjectDTO;
import com.tasktracker.dto.ProjectRequest;
import com.tasktracker.model.Project;
import com.tasktracker.model.ProjectStatus;
import com.tasktracker.model.TeamMember;
import com.tasktracker.repository.ProjectRepository;
import com.tasktracker.repository.TeamMemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.NoSuchElementException;

@Service
@RequiredArgsConstructor
@Transactional
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final TeamMemberRepository memberRepository;

    @Transactional(readOnly = true)
    public List<ProjectDTO> findAll() {
        return projectRepository.findAll().stream().map(this::toDTO).toList();
    }

    @Transactional(readOnly = true)
    public ProjectDTO findById(Long id) {
        return projectRepository.findById(id).map(this::toDTO)
            .orElseThrow(() -> new NoSuchElementException("Proyecto no encontrado: " + id));
    }

    public ProjectDTO create(ProjectRequest req) {
        Project project = Project.builder()
            .name(req.name())
            .description(req.description())
            .color(req.color())
            .status(parseStatus(req.status()))
            .build();
        return toDTO(projectRepository.save(project));
    }

    public ProjectDTO update(Long id, ProjectRequest req) {
        Project project = projectRepository.findById(id)
            .orElseThrow(() -> new NoSuchElementException("Proyecto no encontrado: " + id));
        project.setName(req.name());
        project.setDescription(req.description());
        if (req.color() != null) project.setColor(req.color());
        if (req.status() != null) project.setStatus(parseStatus(req.status()));
        return toDTO(projectRepository.save(project));
    }

    public void delete(Long id) {
        if (!projectRepository.existsById(id))
            throw new NoSuchElementException("Proyecto no encontrado: " + id);
        projectRepository.deleteById(id);
    }

    public ProjectDTO addMember(Long projectId, Long memberId) {
        Project project = projectRepository.findById(projectId)
            .orElseThrow(() -> new NoSuchElementException("Proyecto no encontrado: " + projectId));
        TeamMember member = memberRepository.findById(memberId)
            .orElseThrow(() -> new NoSuchElementException("Miembro no encontrado: " + memberId));
        project.getMembers().add(member);
        return toDTO(projectRepository.save(project));
    }

    public ProjectDTO removeMember(Long projectId, Long memberId) {
        Project project = projectRepository.findById(projectId)
            .orElseThrow(() -> new NoSuchElementException("Proyecto no encontrado: " + projectId));
        project.getMembers().removeIf(m -> m.getId().equals(memberId));
        return toDTO(projectRepository.save(project));
    }

    private ProjectDTO toDTO(Project p) {
        return new ProjectDTO(
            p.getId(), p.getName(), p.getDescription(), p.getColor(),
            p.getStatus() != null ? p.getStatus().name() : null,
            p.getCreatedAt(), p.getMembers().size()
        );
    }

    private ProjectStatus parseStatus(String rawStatus) {
        if (rawStatus == null || rawStatus.isBlank()) {
            return ProjectStatus.INITIATED;
        }
        try {
            return ProjectStatus.valueOf(rawStatus.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Estado de proyecto no válido: '" + rawStatus + "'");
        }
    }
}

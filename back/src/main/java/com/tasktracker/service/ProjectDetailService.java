package com.tasktracker.service;

import com.tasktracker.dto.*;
import com.tasktracker.repository.ProjectRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service @RequiredArgsConstructor
public class ProjectDetailService {
    private final ProjectService projects;
    private final ProjectRepository projectRepository;
    private final TeamMemberService members;
    private final OvertimeService overtime;

    @Transactional(readOnly = true)
    public ProjectDetailDTO get(Long id) {
        var project = projects.findById(id);
        var memberList = projectRepository.findById(id).orElseThrow().getMembers().stream()
            .map(m -> m.getId()).sorted().map(members::findById).toList();
        return new ProjectDetailDTO(project, memberList, overtime.forProject(id));
    }
}

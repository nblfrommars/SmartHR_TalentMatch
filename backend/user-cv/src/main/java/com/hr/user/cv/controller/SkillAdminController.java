package com.hr.user.cv.controller;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.hr.user.cv.skill.SkillAdminService;
import com.hr.user.cv.skill.SkillAdminService.Alias;
import com.hr.user.cv.skill.SkillAdminService.Item;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;

@RestController
@Validated
@RequestMapping("/api/v1/skills/admin")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class SkillAdminController {
    private final SkillAdminService service;

    public record SkillRequest(@NotBlank @Size(max = 255) String title, @Size(max = 255) String nameEn,
            @Size(max = 100) String groupName, @Size(max = 4000) String description, boolean hidden) {}

    public record AliasRequest(@NotBlank @Size(max = 255) String name) {}

    public record SkillPage(List<Item> items, int totalPages) {}

    @GetMapping
    public SkillPage list(@RequestParam(defaultValue = "") @Size(max = 255) String q,
            @RequestParam(defaultValue = "0") @Min(0) int page) {
        Page<Item> result = service.list(q, page);
        return new SkillPage(result.getContent(), result.getTotalPages());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Item create(@Valid @RequestBody SkillRequest request) {
        return service.save(null, request.title(), request.nameEn(), request.groupName(), request.description(), false);
    }

    @PutMapping("/{skillId}")
    public Item update(@PathVariable long skillId, @Valid @RequestBody SkillRequest request) {
        return service.save(skillId, request.title(), request.nameEn(), request.groupName(), request.description(),
                request.hidden());
    }

    @DeleteMapping("/{skillId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void hide(@PathVariable long skillId) {
        service.hide(skillId);
    }

    @GetMapping("/{skillId}/aliases")
    public List<Alias> listAliases(@PathVariable long skillId) {
        return service.listAliases(skillId);
    }

    @PostMapping("/{skillId}/aliases")
    @ResponseStatus(HttpStatus.CREATED)
    public Alias createAlias(@PathVariable long skillId, @Valid @RequestBody AliasRequest request) {
        return service.saveAlias(skillId, null, request.name());
    }

    @PutMapping("/{skillId}/aliases/{aliasId}")
    public Alias updateAlias(@PathVariable long skillId, @PathVariable long aliasId,
            @Valid @RequestBody AliasRequest request) {
        return service.saveAlias(skillId, aliasId, request.name());
    }

    @DeleteMapping("/{skillId}/aliases/{aliasId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAlias(@PathVariable long skillId, @PathVariable long aliasId) {
        service.deleteAlias(skillId, aliasId);
    }
}

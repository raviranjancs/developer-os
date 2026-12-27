package com.raviranjan.os.controller;

import com.raviranjan.os.common.ApiResponse;
import com.raviranjan.os.dto.template.TemplateDtos.TemplateDto;
import com.raviranjan.os.service.TemplateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Public template catalogue (Phase 5). PUBLISHED templates only, sorted
 * by sortOrder; draft/archived/unknown keys are 404. GET-only permitAll
 * in SecurityConfig.
 */
@RestController
@RequestMapping("/api/v1/templates")
@Tag(name = "Templates", description = "Public Showcase template catalogue")
public class TemplateController {

    private final TemplateService templateService;

    public TemplateController(TemplateService templateService) {
        this.templateService = templateService;
    }

    @GetMapping
    @Operation(summary = "List published templates (entitled=true iff FREE)")
    public ResponseEntity<ApiResponse<List<TemplateDto>>> list() {
        return ResponseEntity.ok(ApiResponse.success(templateService.listPublic()));
    }

    @GetMapping("/{key}")
    @Operation(summary = "One published template; draft/archived/unknown = 404")
    public ResponseEntity<ApiResponse<TemplateDto>> get(@PathVariable String key) {
        return ResponseEntity.ok(ApiResponse.success(templateService.getPublic(key)));
    }
}

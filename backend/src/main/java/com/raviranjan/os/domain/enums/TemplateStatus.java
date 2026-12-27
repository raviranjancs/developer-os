package com.raviranjan.os.domain.enums;

/**
 * Template registry lifecycle (Phase 5). Only {@code PUBLISHED} templates
 * are visible/selectable/previewable by users; {@code DRAFT} and
 * {@code ARCHIVED} are super-admin-only and 404 in public.
 */
public enum TemplateStatus {
    DRAFT,
    PUBLISHED,
    ARCHIVED
}

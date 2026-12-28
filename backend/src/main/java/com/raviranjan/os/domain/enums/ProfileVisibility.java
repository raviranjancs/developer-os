package com.raviranjan.os.domain.enums;

/**
 * VEYRA Phase 2 profile privacy. PUBLIC (default, pre-Phase-2 behaviour):
 * a published portfolio serves at /u/{username}. PRIVATE: every public
 * read of that user (portfolio snapshot, activity, Ask AI, contact,
 * sitemap) is a plain 404, exactly like an unpublished portfolio. The
 * owner dashboard/preview is unaffected.
 */
public enum ProfileVisibility { PUBLIC, PRIVATE }

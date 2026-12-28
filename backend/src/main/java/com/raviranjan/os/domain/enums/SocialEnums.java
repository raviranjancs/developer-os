package com.raviranjan.os.domain.enums;
/** Social Phase A enums (docs/SOCIAL.md). Stored as strings. */
public final class SocialEnums {
    private SocialEnums() {}
    public enum SocialPostType { TEXT, IMAGE, CODE, PROJECT_LINK }
    public enum SocialVisibility { PUBLIC, FOLLOWERS }
    /** Auto-share sources; settings only in Phase A, default OFF. */
    public enum AutoshareSource { GITHUB_ACTIVITY, PORTFOLIO_PUBLISH, PROJECT_UPDATE }
}

package com.raviranjan.os.dto.me;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * PATCH /api/v1/me payload. Only displayName is editable here;
 * username/email/roles can never be set by the client.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class MeAccountUpdateRequest {
    @NotBlank @Size(max = 150) private String displayName;

    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
}

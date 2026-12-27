package com.raviranjan.os.dto.auth;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@JsonIgnoreProperties(ignoreUnknown = true)
public class ForgotPasswordRequest {
    @NotBlank @Email
    private String email;
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
}

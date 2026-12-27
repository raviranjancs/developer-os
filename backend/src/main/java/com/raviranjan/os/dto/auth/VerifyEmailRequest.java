package com.raviranjan.os.dto.auth;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@JsonIgnoreProperties(ignoreUnknown = true)
public class VerifyEmailRequest {
    @NotBlank
    private String token;
    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }
}

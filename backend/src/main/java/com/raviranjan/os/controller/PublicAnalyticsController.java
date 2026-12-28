package com.raviranjan.os.controller;

import com.raviranjan.os.common.ApiResponse;
import com.raviranjan.os.dto.analytics.AnalyticsDtos.BeaconRequest;
import com.raviranjan.os.dto.analytics.AnalyticsDtos.BeaconResponse;
import com.raviranjan.os.service.AnalyticsBeaconService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * VEYRA Phase 5 analytics beacon. The servlet request is deliberately
 * not even a parameter: no IP address or user agent is read or stored.
 */
@RestController
@Tag(name = "Public Analytics", description = "Privacy-preserving page/event beacon (no IP stored)")
public class PublicAnalyticsController {

    private final AnalyticsBeaconService beaconService;

    public PublicAnalyticsController(AnalyticsBeaconService beaconService) {
        this.beaconService = beaconService;
    }

    @PostMapping("/api/v1/public/analytics/beacon")
    @Operation(summary = "Record a public analytics event (allow-listed type, "
            + "path only; no IP/user-agent stored)")
    public ResponseEntity<ApiResponse<BeaconResponse>> beacon(
            @RequestBody BeaconRequest request) {
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(ApiResponse.success(beaconService.record(request)));
    }
}

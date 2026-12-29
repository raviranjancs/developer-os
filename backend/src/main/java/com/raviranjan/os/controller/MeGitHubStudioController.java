package com.raviranjan.os.controller;
import com.fasterxml.jackson.databind.JsonNode;
import com.raviranjan.os.common.ApiResponse;
import com.raviranjan.os.domain.enums.ProviderType;
import com.raviranjan.os.repository.IntegrationAccountRepository;
import com.raviranjan.os.security.UserPrincipal;
import com.raviranjan.os.service.IntegrationStatsService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.time.Instant;
import java.util.UUID;
/** Phase 9A GitHub Studio: owner view over the existing integration
 *  stats cache. Token state is a boolean only — the server-side
 *  GITHUB_TOKEN value is never exposed. */
@RestController @RequestMapping("/api/v1/me/github-studio")
public class MeGitHubStudioController{
 public record GitHubStudioDto(boolean connected,String username,boolean enabled,
   boolean tokenConfigured,String tokenNote,String health,Instant lastSyncAt,
   JsonNode stats,Instant statsFetchedAt){}
 private final IntegrationAccountRepository accounts;
 private final IntegrationStatsService stats;
 private final boolean tokenConfigured;
 public MeGitHubStudioController(IntegrationAccountRepository accounts,
   IntegrationStatsService stats,
   @Value("${GITHUB_TOKEN:${GITHUB_API_TOKEN:}}") String token){
  this.accounts=accounts;this.stats=stats;
  this.tokenConfigured=token!=null&&!token.isBlank();}
 @GetMapping public ResponseEntity<ApiResponse<GitHubStudioDto>> get(Authentication a){
  UUID owner=owner(a);
  var account=accounts.findByOwnerIdAndProvider(owner,ProviderType.GITHUB);
  String note=tokenConfigured
   ? "Server GitHub token configured: GraphQL contribution calendar and higher rate limits available."
   : "Server GitHub token not configured (GITHUB_TOKEN on the backend host): unauthenticated rate limits apply and the contribution calendar uses labelled fallbacks. Repositories/stars may be unavailable when rate-limited.";
  if(account.isEmpty())return ResponseEntity.ok(ApiResponse.success(
   new GitHubStudioDto(false,null,false,tokenConfigured,note,null,null,null,null)));
  var acc=account.get();
  JsonNode payload=null;Instant fetchedAt=null;
  if(acc.isEnabled()){
   var activity=stats.activityForOwner(owner);
   payload=activity.providers().get("github");
   fetchedAt=activity.fetchedAt();}
  return ResponseEntity.ok(ApiResponse.success(new GitHubStudioDto(true,
   acc.getAccountIdentifier(),acc.isEnabled(),tokenConfigured,note,
   acc.getHealthStatus()==null?null:acc.getHealthStatus().name(),
   acc.getLastSyncAt(),payload,fetchedAt)));}
 private UUID owner(Authentication a){if(a!=null&&a.getPrincipal() instanceof UserPrincipal p&&!p.isAdmin())return p.getId();
  throw new AccessDeniedException("User access required");}
}

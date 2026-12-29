package com.raviranjan.os.controller;
import com.raviranjan.os.common.ApiResponse;
import com.raviranjan.os.security.UserPrincipal;
import com.raviranjan.os.service.CodePlaygroundService;
import com.raviranjan.os.service.CodePlaygroundService.*;
import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.*;
@RestController @RequestMapping("/api/v1/me/playgrounds")
public class MePlaygroundController{
 private final CodePlaygroundService s;
 public MePlaygroundController(CodePlaygroundService s){this.s=s;}
 @GetMapping public ResponseEntity<ApiResponse<List<PlaygroundDto>>> list(Authentication a){return ok(s.list(owner(a)));}
 @GetMapping("/languages") public ResponseEntity<ApiResponse<List<LanguageDto>>> languages(Authentication a){owner(a);return ok(s.languages());}
 @GetMapping("/{id}") public ResponseEntity<ApiResponse<PlaygroundDto>> get(@PathVariable UUID id,Authentication a){return ok(s.get(owner(a),id));}
 @PostMapping public ResponseEntity<ApiResponse<PlaygroundDto>> create(@Valid @RequestBody PlaygroundRequest r,Authentication a){
  return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(s.create(owner(a),r)));}
 @PutMapping("/{id}") public ResponseEntity<ApiResponse<PlaygroundDto>> update(@PathVariable UUID id,@Valid @RequestBody PlaygroundRequest r,Authentication a){return ok(s.update(owner(a),id,r));}
 @DeleteMapping("/{id}") public ResponseEntity<ApiResponse<Void>> delete(@PathVariable UUID id,Authentication a){
  s.delete(owner(a),id);return ResponseEntity.ok(ApiResponse.success("Deleted",null));}
 /** Run the SAVED playground in the isolated sandbox. 200 with
  *  configured=false while SANDBOX_RUN_URL is unset (Coming Soon). */
 @PostMapping("/{id}/run") public ResponseEntity<ApiResponse<RunResult>> run(@PathVariable UUID id,Authentication a){return ok(s.run(owner(a),id));}
 private <T> ResponseEntity<ApiResponse<T>> ok(T v){return ResponseEntity.ok(ApiResponse.success(v));}
 private UUID owner(Authentication a){if(a!=null&&a.getPrincipal() instanceof UserPrincipal p&&!p.isAdmin())return p.getId();
  throw new AccessDeniedException("User access required");}
}

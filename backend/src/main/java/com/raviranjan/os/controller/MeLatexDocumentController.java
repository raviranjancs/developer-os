package com.raviranjan.os.controller;
import com.raviranjan.os.common.ApiResponse;
import com.raviranjan.os.security.UserPrincipal;
import com.raviranjan.os.service.LatexDocumentService;
import com.raviranjan.os.service.LatexDocumentService.*;
import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.*;
@RestController @RequestMapping("/api/v1/me/latex-documents")
public class MeLatexDocumentController{
 private final LatexDocumentService s;
 public MeLatexDocumentController(LatexDocumentService s){this.s=s;}
 @GetMapping public ResponseEntity<ApiResponse<List<DocumentDto>>> list(Authentication a){return ok(s.list(owner(a)));}
 @GetMapping("/templates") public ResponseEntity<ApiResponse<List<TemplateDto>>> templates(Authentication a){owner(a);return ok(s.templates());}
 @GetMapping("/{id}") public ResponseEntity<ApiResponse<DocumentDto>> get(@PathVariable UUID id,Authentication a){return ok(s.get(owner(a),id));}
 @PostMapping public ResponseEntity<ApiResponse<DocumentDto>> create(@Valid @RequestBody DocumentRequest r,Authentication a){
  return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(s.create(owner(a),r)));}
 @PutMapping("/{id}") public ResponseEntity<ApiResponse<DocumentDto>> update(@PathVariable UUID id,@Valid @RequestBody DocumentRequest r,Authentication a){return ok(s.update(owner(a),id,r));}
 @DeleteMapping("/{id}") public ResponseEntity<ApiResponse<Void>> delete(@PathVariable UUID id,Authentication a){
  s.delete(owner(a),id);return ResponseEntity.ok(ApiResponse.success("Deleted",null));}
 @PostMapping("/{id}/compile") public ResponseEntity<ApiResponse<CompileResult>> compile(@PathVariable UUID id,Authentication a){return ok(s.compile(owner(a),id));}
 private <T> ResponseEntity<ApiResponse<T>> ok(T v){return ResponseEntity.ok(ApiResponse.success(v));}
 private UUID owner(Authentication a){if(a!=null&&a.getPrincipal() instanceof UserPrincipal p&&!p.isAdmin())return p.getId();
  throw new AccessDeniedException("User access required");}}

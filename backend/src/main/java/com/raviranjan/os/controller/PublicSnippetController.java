package com.raviranjan.os.controller;
import com.raviranjan.os.common.ApiResponse;
import com.raviranjan.os.service.CodeSnippetService;
import com.raviranjan.os.service.CodeSnippetService.SnippetDto;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/v1/public/snippets")
public class PublicSnippetController{
 private final CodeSnippetService s;
 public PublicSnippetController(CodeSnippetService s){this.s=s;}
 @GetMapping("/{slug}") public ResponseEntity<ApiResponse<SnippetDto>> get(@PathVariable String slug){
  return ResponseEntity.ok(ApiResponse.success(s.publicBySlug(slug)));}
}

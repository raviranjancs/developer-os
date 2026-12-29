package com.raviranjan.os.controller;
import com.raviranjan.os.common.ApiResponse;
import com.raviranjan.os.service.CodePlaygroundService;
import com.raviranjan.os.service.CodePlaygroundService.PlaygroundDto;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/v1/public/playgrounds")
public class PublicPlaygroundController{
 private final CodePlaygroundService s;
 public PublicPlaygroundController(CodePlaygroundService s){this.s=s;}
 @GetMapping("/{slug}") public ResponseEntity<ApiResponse<PlaygroundDto>> get(@PathVariable String slug){
  return ResponseEntity.ok(ApiResponse.success(s.publicBySlug(slug)));}
}

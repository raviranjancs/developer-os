package com.raviranjan.os.controller;
import com.fasterxml.jackson.databind.JsonNode;
import com.raviranjan.os.common.ApiResponse;
import com.raviranjan.os.dto.business.BusinessDtos.*;
import com.raviranjan.os.security.ClientIpResolver;
import com.raviranjan.os.security.UserPrincipal;
import com.raviranjan.os.service.BusinessPortfolioService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.List; import java.util.Map; import java.util.UUID;
/** Phase 4 Business Portfolio: owner API /api/v1/me/business + public /api/v1/public/b/{slug}. */
@RestController
public class BusinessPortfolioController {
    private final BusinessPortfolioService service;
    private final ClientIpResolver ip;
    public BusinessPortfolioController(BusinessPortfolioService s, ClientIpResolver ip){service=s;this.ip=ip;}
    private UUID owner(Authentication a){
        if(a!=null&&a.getPrincipal() instanceof UserPrincipal p&&!p.isAdmin())return p.getId();
        throw new AccessDeniedException("User access required");}
    @GetMapping("/api/v1/me/business") public ResponseEntity<ApiResponse<BusinessDto>> get(Authentication a){
        return ResponseEntity.ok(ApiResponse.success(service.getOwn(owner(a)).orElse(null)));}
    @PostMapping("/api/v1/me/business") public ResponseEntity<ApiResponse<BusinessDto>> create(@RequestBody BusinessRequest r,Authentication a){
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Created",service.create(owner(a),r)));}
    @PutMapping("/api/v1/me/business") public ResponseEntity<ApiResponse<BusinessDto>> update(@RequestBody BusinessRequest r,Authentication a){
        return ResponseEntity.ok(ApiResponse.success(service.update(owner(a),r)));}
    @DeleteMapping("/api/v1/me/business") public ResponseEntity<ApiResponse<Map<String,Object>>> delete(Authentication a){
        service.delete(owner(a));return ResponseEntity.ok(ApiResponse.success("Deleted",Map.of("deleted",true)));}
    @PostMapping("/api/v1/me/business/publish") public ResponseEntity<ApiResponse<BusinessDto>> publish(Authentication a){
        return ResponseEntity.ok(ApiResponse.success("Published",service.publish(owner(a))));}
    @PostMapping("/api/v1/me/business/unpublish") public ResponseEntity<ApiResponse<BusinessDto>> unpublish(Authentication a){
        return ResponseEntity.ok(ApiResponse.success("Unpublished",service.unpublish(owner(a))));}
    @PostMapping("/api/v1/me/business/services") public ResponseEntity<ApiResponse<ServiceItem>> addService(@RequestBody ServiceRequest r,Authentication a){
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(service.addService(owner(a),r)));}
    @PutMapping("/api/v1/me/business/services/{id}") public ResponseEntity<ApiResponse<ServiceItem>> updService(@PathVariable UUID id,@RequestBody ServiceRequest r,Authentication a){
        return ResponseEntity.ok(ApiResponse.success(service.updateService(owner(a),id,r)));}
    @DeleteMapping("/api/v1/me/business/services/{id}") public ResponseEntity<ApiResponse<Map<String,Object>>> delService(@PathVariable UUID id,Authentication a){
        service.deleteService(owner(a),id);return ok();}
    @PostMapping("/api/v1/me/business/products") public ResponseEntity<ApiResponse<Product>> addProduct(@RequestBody ProductRequest r,Authentication a){
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(service.addProduct(owner(a),r)));}
    @PutMapping("/api/v1/me/business/products/{id}") public ResponseEntity<ApiResponse<Product>> updProduct(@PathVariable UUID id,@RequestBody ProductRequest r,Authentication a){
        return ResponseEntity.ok(ApiResponse.success(service.updateProduct(owner(a),id,r)));}
    @DeleteMapping("/api/v1/me/business/products/{id}") public ResponseEntity<ApiResponse<Map<String,Object>>> delProduct(@PathVariable UUID id,Authentication a){
        service.deleteProduct(owner(a),id);return ok();}
    @PostMapping("/api/v1/me/business/gallery") public ResponseEntity<ApiResponse<GalleryItem>> addGallery(@RequestBody GalleryRequest r,Authentication a){
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(service.addGallery(owner(a),r)));}
    @PutMapping("/api/v1/me/business/gallery/{id}") public ResponseEntity<ApiResponse<GalleryItem>> updGallery(@PathVariable UUID id,@RequestBody GalleryRequest r,Authentication a){
        return ResponseEntity.ok(ApiResponse.success(service.updateGallery(owner(a),id,r)));}
    @DeleteMapping("/api/v1/me/business/gallery/{id}") public ResponseEntity<ApiResponse<Map<String,Object>>> delGallery(@PathVariable UUID id,Authentication a){
        service.deleteGallery(owner(a),id);return ok();}
    @PostMapping("/api/v1/me/business/testimonials") public ResponseEntity<ApiResponse<Testimonial>> addTestimonial(@RequestBody TestimonialRequest r,Authentication a){
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(service.addTestimonial(owner(a),r)));}
    @PutMapping("/api/v1/me/business/testimonials/{id}") public ResponseEntity<ApiResponse<Testimonial>> updTestimonial(@PathVariable UUID id,@RequestBody TestimonialRequest r,Authentication a){
        return ResponseEntity.ok(ApiResponse.success(service.updateTestimonial(owner(a),id,r)));}
    @DeleteMapping("/api/v1/me/business/testimonials/{id}") public ResponseEntity<ApiResponse<Map<String,Object>>> delTestimonial(@PathVariable UUID id,Authentication a){
        service.deleteTestimonial(owner(a),id);return ok();}
    @PutMapping("/api/v1/me/business/reorder/{kind}") public ResponseEntity<ApiResponse<Map<String,Object>>> reorder(@PathVariable String kind,@RequestBody List<UUID> ids,Authentication a){
        service.reorder(owner(a),kind,ids);return ok();}
    private ResponseEntity<ApiResponse<Map<String,Object>>> ok(){
        return ResponseEntity.ok(ApiResponse.success("Done",Map.of("ok",true)));}
    @GetMapping("/api/v1/public/b/{slug}") public ResponseEntity<ApiResponse<JsonNode>> publicBusiness(@PathVariable String slug){
        return ResponseEntity.ok(ApiResponse.success(service.getPublic(slug)));}
    @GetMapping("/api/v1/public/sitemap-businesses") public ResponseEntity<ApiResponse<List<SitemapBusinessDto>>> sitemap(){
        return ResponseEntity.ok(ApiResponse.success(service.sitemap()));}
    @PostMapping("/api/v1/public/b/{slug}/enquiry") public ResponseEntity<ApiResponse<EnquiryResponse>> enquiry(
            @PathVariable String slug,@RequestBody(required=false) EnquiryRequest r,HttpServletRequest req){
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(
            "Thank you. Your enquiry has been received.",
            service.submitEnquiry(slug,r,ip.resolveClientIp(req))));}
}

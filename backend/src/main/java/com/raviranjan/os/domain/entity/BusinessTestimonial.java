package com.raviranjan.os.domain.entity;
import com.raviranjan.os.common.BaseEntity;
import jakarta.persistence.*;
import java.util.UUID;
@Entity @Table(name="business_testimonials")
public class BusinessTestimonial extends BaseEntity {
 @Column(name="business_id",nullable=false) private UUID businessId;
 @Column(name="owner_id",nullable=false) private UUID ownerId;
 @Column(name="sort_order",nullable=false) private int sortOrder;
 @Column(nullable=false,length=150) private String author;
 @Column(length=150) private String role;
 @Column(nullable=false,columnDefinition="TEXT") private String quote;
 @Column() private Integer rating;

 public UUID getBusinessId(){return businessId;} public void setBusinessId(UUID v){businessId=v;}
 public UUID getOwnerId(){return ownerId;} public void setOwnerId(UUID v){ownerId=v;}
 public int getSortOrder(){return sortOrder;} public void setSortOrder(int v){sortOrder=v;}
 public String getAuthor(){return author;} public void setAuthor(String v){author=v;}
 public String getRole(){return role;} public void setRole(String v){role=v;}
 public String getQuote(){return quote;} public void setQuote(String v){quote=v;}
 public Integer getRating(){return rating;} public void setRating(Integer v){rating=v;}

}

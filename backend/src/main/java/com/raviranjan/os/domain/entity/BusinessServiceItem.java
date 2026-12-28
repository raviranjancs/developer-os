package com.raviranjan.os.domain.entity;
import com.raviranjan.os.common.BaseEntity;
import jakarta.persistence.*;
import java.util.UUID;
@Entity @Table(name="business_services")
public class BusinessServiceItem extends BaseEntity {
 @Column(name="business_id",nullable=false) private UUID businessId;
 @Column(name="owner_id",nullable=false) private UUID ownerId;
 @Column(name="sort_order",nullable=false) private int sortOrder;
 @Column(nullable=false,length=200) private String title;
 @Column(columnDefinition="TEXT") private String description;
 @Column(name="price_text",length=100) private String priceText;

 public UUID getBusinessId(){return businessId;} public void setBusinessId(UUID v){businessId=v;}
 public UUID getOwnerId(){return ownerId;} public void setOwnerId(UUID v){ownerId=v;}
 public int getSortOrder(){return sortOrder;} public void setSortOrder(int v){sortOrder=v;}
 public String getTitle(){return title;} public void setTitle(String v){title=v;}
 public String getDescription(){return description;} public void setDescription(String v){description=v;}
 public String getPriceText(){return priceText;} public void setPriceText(String v){priceText=v;}

}

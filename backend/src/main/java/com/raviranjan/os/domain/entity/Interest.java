package com.raviranjan.os.domain.entity;
import com.raviranjan.os.common.BaseEntity;
import jakarta.persistence.*;
/** Social Phase B interest catalogue row (seeded from InterestCatalogue). */
@Entity @Table(name="interests", uniqueConstraints=@UniqueConstraint(name="uq_interests_slug", columnNames="slug"))
public class Interest extends BaseEntity {
 @Column(nullable=false,length=60) private String slug;
 @Column(nullable=false,length=80) private String label;
 @Column(name="sort_order",nullable=false) private int sortOrder;
 public String getSlug(){return slug;} public void setSlug(String v){slug=v;}
 public String getLabel(){return label;} public void setLabel(String v){label=v;}
 public int getSortOrder(){return sortOrder;} public void setSortOrder(int v){sortOrder=v;}
}

package com.raviranjan.os.service;
import com.raviranjan.os.domain.entity.CodeSnippet;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.repository.CodeSnippetRepository;
import jakarta.validation.constraints.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;
/** Owner-scoped code snippets. Public share page only for PUBLIC
 *  snippets via an unguessable slug; private = 404 to everyone else. */
@Service
public class CodeSnippetService {
 public record SnippetDto(UUID id,String title,String language,String description,String code,
   String visibility,String shareSlug,List<String> tags,Instant createdAt,Instant updatedAt){}
 public record SnippetRequest(@NotBlank @Size(max=160) String title,
   @NotBlank @Size(max=40) String language,@Size(max=500) String description,
   @NotBlank @Size(max=100000) String code,@Size(max=10) String visibility,
   @Size(max=10) List<@Size(max=40) String> tags){}
 static final int MAX_SNIPPETS=200;
 private static final char[] SLUG_CHARS="abcdefghijklmnopqrstuvwxyz0123456789".toCharArray();
 private final CodeSnippetRepository repo; private final SecureRandom random=new SecureRandom();
 public CodeSnippetService(CodeSnippetRepository repo){this.repo=repo;}
 public List<SnippetDto> list(UUID owner){return repo.findByOwnerIdAndDeletedAtIsNullOrderByUpdatedAtDesc(owner).stream().map(this::dto).toList();}
 public SnippetDto get(UUID owner,UUID id){return dto(find(owner,id));}
 @Transactional public SnippetDto create(UUID owner,SnippetRequest r){
  if(repo.countByOwnerIdAndDeletedAtIsNull(owner)>=MAX_SNIPPETS)
   throw new IllegalArgumentException("Snippet limit reached ("+MAX_SNIPPETS+")");
  CodeSnippet s=new CodeSnippet();s.setOwnerId(owner);s.setShareSlug(newSlug());apply(s,r);
  return dto(repo.save(s));}
 @Transactional public SnippetDto update(UUID owner,UUID id,SnippetRequest r){
  CodeSnippet s=find(owner,id);apply(s,r);return dto(repo.save(s));}
 @Transactional public void delete(UUID owner,UUID id){
  CodeSnippet s=find(owner,id);s.setDeletedAt(Instant.now());repo.save(s);}
 public SnippetDto publicBySlug(String slug){
  if(slug==null||slug.isBlank()||slug.length()>32)throw new ResourceNotFoundException("Snippet not found");
  return repo.findByShareSlugAndVisibilityAndDeletedAtIsNull(slug.trim(),"PUBLIC")
   .map(this::dto).orElseThrow(()->new ResourceNotFoundException("Snippet not found"));}
 private CodeSnippet find(UUID owner,UUID id){return repo.findByIdAndOwnerIdAndDeletedAtIsNull(id,owner)
  .orElseThrow(()->new ResourceNotFoundException("Snippet not found"));}
 private void apply(CodeSnippet s,SnippetRequest r){
  String v=r.visibility()==null||r.visibility().isBlank()?"PRIVATE":r.visibility().trim().toUpperCase(Locale.ROOT);
  if(!v.equals("PUBLIC")&&!v.equals("PRIVATE"))throw new IllegalArgumentException("Visibility must be PUBLIC or PRIVATE");
  if(r.code()==null||r.code().length()>100000)throw new IllegalArgumentException("Code too large (max 100000 characters)");
  s.setTitle(r.title().trim());s.setLanguage(r.language().trim().toLowerCase(Locale.ROOT));
  s.setDescription(r.description()==null||r.description().isBlank()?null:r.description().trim());
  s.setCode(r.code());s.setVisibility(v);
  List<String> tags=r.tags()==null?List.of():r.tags().stream().filter(t->t!=null&&!t.isBlank())
    .map(t->t.trim().toLowerCase(Locale.ROOT)).distinct().limit(10).toList();
  s.setTags(tags.isEmpty()?null:String.join(",",tags));}
 private String newSlug(){for(int i=0;i<20;i++){StringBuilder b=new StringBuilder();
   for(int j=0;j<16;j++)b.append(SLUG_CHARS[random.nextInt(SLUG_CHARS.length)]);
   if(!repo.existsByShareSlug(b.toString()))return b.toString();}
  throw new IllegalStateException("Could not allocate share slug");}
 private SnippetDto dto(CodeSnippet s){return new SnippetDto(s.getId(),s.getTitle(),s.getLanguage(),
  s.getDescription(),s.getCode(),s.getVisibility(),s.getShareSlug(),
  s.getTags()==null||s.getTags().isBlank()?List.of():List.of(s.getTags().split(",")),
  s.getCreatedAt(),s.getUpdatedAt());}
}

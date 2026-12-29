package com.raviranjan.os.service;
import com.raviranjan.os.domain.entity.CodeSnippet;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.repository.CodeSnippetRepository;
import com.raviranjan.os.service.CodeSnippetService.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class CodeSnippetServiceTest{
 private final CodeSnippetRepository repo=mock(CodeSnippetRepository.class);
 private final CodeSnippetService s=new CodeSnippetService(repo);
 private final UUID owner=UUID.randomUUID();
 private CodeSnippet stored(String visibility){
  CodeSnippet c=new CodeSnippet();c.setId(UUID.randomUUID());c.setOwnerId(owner);
  c.setTitle("T");c.setLanguage("java");c.setCode("class A{}");c.setVisibility(visibility);
  c.setShareSlug("abcdefgh12345678");return c;}
 @Test void createDefaultsPrivateWithSlug(){
  when(repo.save(any())).thenAnswer(i->{CodeSnippet c=i.getArgument(0);c.setId(UUID.randomUUID());return c;});
  SnippetDto d=s.create(owner,new SnippetRequest("Hello","Java",null,"class A{}",null,List.of("Spring","spring")));
  assertEquals("PRIVATE",d.visibility());assertEquals(16,d.shareSlug().length());
  assertEquals(List.of("spring"),d.tags());}
 @Test void crossUserIs404(){
  UUID id=UUID.randomUUID();
  when(repo.findByIdAndOwnerIdAndDeletedAtIsNull(id,owner)).thenReturn(Optional.empty());
  assertThrows(ResourceNotFoundException.class,()->s.get(owner,id));
  assertThrows(ResourceNotFoundException.class,()->s.delete(owner,id));}
 @Test void publicSlugOnlyWhenPublic(){
  CodeSnippet pub=stored("PUBLIC");
  when(repo.findByShareSlugAndVisibilityAndDeletedAtIsNull(pub.getShareSlug(),"PUBLIC"))
   .thenReturn(Optional.of(pub));
  assertEquals("T",s.publicBySlug(pub.getShareSlug()).title());
  when(repo.findByShareSlugAndVisibilityAndDeletedAtIsNull("privateslug00000","PUBLIC"))
   .thenReturn(Optional.empty());
  assertThrows(ResourceNotFoundException.class,()->s.publicBySlug("privateslug00000"));}
 @Test void invalidVisibilityAndOversizeRejected(){
  assertThrows(IllegalArgumentException.class,()->s.create(owner,
   new SnippetRequest("x","java",null,"code","FRIENDS",null)));
  assertThrows(IllegalArgumentException.class,()->s.create(owner,
   new SnippetRequest("x","java",null,"a".repeat(100001),"PUBLIC",null)));}
}

package com.raviranjan.os.service;
import com.raviranjan.os.domain.entity.CodePlayground;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.repository.CodePlaygroundRepository;
import com.raviranjan.os.service.CodePlaygroundService.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class CodePlaygroundServiceTest{
 private final CodePlaygroundRepository repo=mock(CodePlaygroundRepository.class);
 private final CodePlaygroundService s=new CodePlaygroundService(repo,"","");
 private final UUID owner=UUID.randomUUID();
 private CodePlayground stored(String visibility){
  CodePlayground p=new CodePlayground();p.setId(UUID.randomUUID());p.setOwnerId(owner);
  p.setTitle("T");p.setLanguage("python");p.setCode("print(1)");p.setVisibility(visibility);
  p.setShareSlug("abcdefgh12345678");return p;}
 @Test void createDefaultsPrivateWithSlugAndComingSoonRun(){
  when(repo.save(any())).thenAnswer(i->{CodePlayground p=i.getArgument(0);p.setId(UUID.randomUUID());return p;});
  PlaygroundDto d=s.create(owner,new PlaygroundRequest("Hello","Python","print(1)",null,null));
  assertEquals("PRIVATE",d.visibility());assertEquals("python",d.language());
  assertEquals(16,d.shareSlug().length());
  CodePlayground st=stored("PRIVATE");st.setId(d.id());
  when(repo.findByIdAndOwnerIdAndDeletedAtIsNull(d.id(),owner)).thenReturn(Optional.of(st));
  RunResult r=s.run(owner,d.id());
  assertEquals("COMING_SOON",r.status());assertFalse(r.configured());assertNull(r.stdout());}
 @Test void crossUserIs404(){
  UUID id=UUID.randomUUID();
  when(repo.findByIdAndOwnerIdAndDeletedAtIsNull(id,owner)).thenReturn(Optional.empty());
  assertThrows(ResourceNotFoundException.class,()->s.get(owner,id));
  assertThrows(ResourceNotFoundException.class,()->s.delete(owner,id));
  assertThrows(ResourceNotFoundException.class,()->s.run(owner,id));}
 @Test void publicSlugOnlyWhenPublic(){
  CodePlayground pub=stored("PUBLIC");
  when(repo.findByShareSlugAndVisibilityAndDeletedAtIsNull(pub.getShareSlug(),"PUBLIC"))
   .thenReturn(Optional.of(pub));
  assertEquals("T",s.publicBySlug(pub.getShareSlug()).title());
  when(repo.findByShareSlugAndVisibilityAndDeletedAtIsNull("privateslug00000","PUBLIC"))
   .thenReturn(Optional.empty());
  assertThrows(ResourceNotFoundException.class,()->s.publicBySlug("privateslug00000"));}
 @Test void invalidLanguageVisibilityAndOversizeRejected(){
  assertThrows(IllegalArgumentException.class,()->s.create(owner,
   new PlaygroundRequest("x","cobol","code",null,null)));
  assertThrows(IllegalArgumentException.class,()->s.create(owner,
   new PlaygroundRequest("x","java","code",null,"FRIENDS")));
  assertThrows(IllegalArgumentException.class,()->s.create(owner,
   new PlaygroundRequest("x","java","a".repeat(100001),null,null)));
  assertThrows(IllegalArgumentException.class,()->s.create(owner,
   new PlaygroundRequest("x","java","code","a".repeat(10001),null)));}
 @Test void languagesHaveStarters(){
  assertEquals(8,s.languages().size());
  assertTrue(s.languages().stream().allMatch(l->l.starterCode()!=null&&!l.starterCode().isBlank()));}
}

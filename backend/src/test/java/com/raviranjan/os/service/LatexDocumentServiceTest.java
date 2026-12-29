package com.raviranjan.os.service;
import com.raviranjan.os.domain.entity.LatexDocument;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.repository.LatexDocumentRepository;
import com.raviranjan.os.service.LatexDocumentService.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class LatexDocumentServiceTest{
 private final LatexDocumentRepository repo=mock(LatexDocumentRepository.class);
 private final LatexDocumentService s=new LatexDocumentService(repo,"","");
 private final UUID owner=UUID.randomUUID();
 @Test void createAndComingSoonCompile(){
  when(repo.save(any())).thenAnswer(i->{LatexDocument d=i.getArgument(0);d.setId(UUID.randomUUID());return d;});
  DocumentDto d=s.create(owner,new DocumentRequest("Doc","blank","\\documentclass{article}"));
  assertEquals("Doc",d.title());
  LatexDocument stored=new LatexDocument();stored.setId(d.id());stored.setOwnerId(owner);
  stored.setTitle("Doc");stored.setContent(d.content());
  when(repo.findByIdAndOwnerIdAndDeletedAtIsNull(d.id(),owner)).thenReturn(Optional.of(stored));
  CompileResult r=s.compile(owner,d.id());
  assertEquals("COMING_SOON",r.status());assertFalse(r.configured());assertNull(r.pdfBase64());}
 @Test void crossUserIs404(){
  UUID id=UUID.randomUUID();
  when(repo.findByIdAndOwnerIdAndDeletedAtIsNull(id,owner)).thenReturn(Optional.empty());
  assertThrows(ResourceNotFoundException.class,()->s.get(owner,id));}
 @Test void dangerousCommandsRejected(){
  assertThrows(IllegalArgumentException.class,()->s.create(owner,
   new DocumentRequest("x",null,"\\write18{rm -rf /}")));
  assertThrows(IllegalArgumentException.class,()->s.create(owner,
   new DocumentRequest("x",null,"\\input{/etc/passwd}")));
  assertThrows(IllegalArgumentException.class,()->s.create(owner,
   new DocumentRequest("x",null,"a".repeat(200001))));}
 @Test void templatesPresent(){assertEquals(3,s.templates().size());}
}

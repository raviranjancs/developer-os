package com.raviranjan.os.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.raviranjan.os.domain.entity.CodePlayground;
import com.raviranjan.os.exception.RateLimitExceededException;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.repository.CodePlaygroundRepository;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Owner-scoped code playgrounds. Code NEVER executes in this app:
 *  only an isolated external sandbox via SANDBOX_RUN_URL, else an
 *  honest COMING_SOON result. Public share page only for PUBLIC
 *  playgrounds via an unguessable slug; private = 404 to everyone else. */
@Service
public class CodePlaygroundService {
    public record PlaygroundDto(UUID id,String title,String language,String code,String stdin,
        String visibility,String shareSlug,Instant createdAt,Instant updatedAt){}
    public record PlaygroundRequest(@NotBlank @Size(max=160) String title,
        @NotBlank @Size(max=40) String language,
        @NotBlank @Size(max=100000) String code,
        @Size(max=10000) String stdin,@Size(max=10) String visibility){}
    public record LanguageDto(String id,String name,String starterCode){}
    public record RunResult(String status,boolean configured,String message,
        String stdout,String stderr,Integer exitCode,Long durationMs){}

    static final int MAX_PLAYGROUNDS=100;
    static final int MAX_CODE=100000;
    static final int MAX_STDIN=10000;
    static final int MAX_RUNS_PER_HOUR=20;
    private static final char[] SLUG_CHARS="abcdefghijklmnopqrstuvwxyz0123456789".toCharArray();
    private final CodePlaygroundRepository repo;
    private final String runUrl; private final String runToken;
    private final SecureRandom random=new SecureRandom();
    private final ObjectMapper mapper=new ObjectMapper();
    private final Map<UUID,Deque<Instant>> runHits=new ConcurrentHashMap<>();

    public CodePlaygroundService(CodePlaygroundRepository repo,
        @Value("${sandbox.run.url:${SANDBOX_RUN_URL:}}") String runUrl,
        @Value("${sandbox.run.token:${SANDBOX_RUN_TOKEN:}}") String runToken){
        this.repo=repo;this.runUrl=runUrl==null?"":runUrl.trim();
        this.runToken=runToken==null?"":runToken.trim();}

    public List<PlaygroundDto> list(UUID owner){
        return repo.findByOwnerIdAndDeletedAtIsNullOrderByUpdatedAtDesc(owner).stream().map(this::dto).toList();}
    public PlaygroundDto get(UUID owner,UUID id){return dto(find(owner,id));}
    @Transactional public PlaygroundDto create(UUID owner,PlaygroundRequest r){
        validate(r);
        if(repo.countByOwnerIdAndDeletedAtIsNull(owner)>=MAX_PLAYGROUNDS)
            throw new IllegalArgumentException("Playground limit reached ("+MAX_PLAYGROUNDS+")");
        CodePlayground p=new CodePlayground();p.setOwnerId(owner);p.setShareSlug(newSlug());apply(p,r);
        return dto(repo.save(p));}
    @Transactional public PlaygroundDto update(UUID owner,UUID id,PlaygroundRequest r){
        validate(r);CodePlayground p=find(owner,id);apply(p,r);return dto(repo.save(p));}
    @Transactional public void delete(UUID owner,UUID id){
        CodePlayground p=find(owner,id);p.setDeletedAt(Instant.now());repo.save(p);}
    public PlaygroundDto publicBySlug(String slug){
        if(slug==null||slug.isBlank()||slug.length()>32)
            throw new ResourceNotFoundException("Playground not found");
        return repo.findByShareSlugAndVisibilityAndDeletedAtIsNull(slug.trim(),"PUBLIC")
            .map(this::dto).orElseThrow(()->new ResourceNotFoundException("Playground not found"));}
    public List<LanguageDto> languages(){return LANGUAGES;}

    public RunResult run(UUID owner,UUID id){
        CodePlayground p=find(owner,id);
        if(runUrl.isBlank())
            return new RunResult("COMING_SOON",false,
              "Running code is coming soon. Your playground is saved; copy the code to run it locally.",
              null,null,null,null);
        checkRate(owner);
        URI uri=runUri();
        try{
            String body=mapper.writeValueAsString(Map.of(
                "language",p.getLanguage(),"code",p.getCode(),
                "stdin",p.getStdin()==null?"":p.getStdin(),
                "timeoutSeconds",5,"memoryMb",256,"network",false));
            HttpRequest.Builder b=HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(10))
                .header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
            if(!runToken.isBlank()) b.header("Authorization","Bearer "+runToken);
            HttpResponse<String> res=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
                .build().send(b.build(),HttpResponse.BodyHandlers.ofString());
            if(res.body()!=null&&res.body().length()>1_000_000)
                return new RunResult("FAILED",true,"Run output too large.",null,null,null,null);
            JsonNode n=mapper.readTree(res.body()==null?"{}":res.body());
            String stdout=text(n,"stdout"),stderr=text(n,"stderr");
            Integer exit=n.path("exitCode").isNumber()?n.path("exitCode").asInt():null;
            Long dur=n.path("durationMs").isNumber()?n.path("durationMs").asLong():null;
            String status=text(n,"status");
            if(res.statusCode()>=200&&res.statusCode()<300){
                String s=("TIMEOUT".equalsIgnoreCase(status))?"TIMEOUT"
                    :(exit!=null&&exit!=0)?"FAILED":"SUCCESS";
                return new RunResult(s,true,
                    "SUCCESS".equals(s)?"Ran successfully.":
                    "TIMEOUT".equals(s)?"Run timed out (5s limit).":"Run finished with errors.",
                    stdout,stderr,exit,dur);}
            String msg=text(n,"message");
            return new RunResult("FAILED",true,msg==null?"Run failed.":msg,stdout,stderr,exit,dur);
        }catch(InterruptedException e){Thread.currentThread().interrupt();
            return new RunResult("FAILED",true,"Run interrupted.",null,null,null,null);}
        catch(Exception e){return new RunResult("FAILED",true,
            "Sandbox unavailable. Try again later.",null,null,null,null);}
    }
    private String text(JsonNode n,String f){
        if(!n.path(f).isTextual())return null;
        String s=n.path(f).asText();
        return s.length()>20000?s.substring(0,20000)+"\n…[truncated]":s;}
    private URI runUri(){
        String u=runUrl.endsWith("/run")?runUrl:runUrl.replaceAll("/+$","")+"/run";
        URI uri=URI.create(u);
        boolean local="localhost".equals(uri.getHost())||"127.0.0.1".equals(uri.getHost());
        if(!"https".equalsIgnoreCase(uri.getScheme())&&!local)
            throw new IllegalStateException("SANDBOX_RUN_URL must be https");
        return uri;}
    private void checkRate(UUID owner){
        Instant cutoff=Instant.now().minus(Duration.ofHours(1));
        Deque<Instant> q=runHits.computeIfAbsent(owner,k->new ArrayDeque<>());
        synchronized(q){while(!q.isEmpty()&&q.peekFirst().isBefore(cutoff))q.pollFirst();
            if(q.size()>=MAX_RUNS_PER_HOUR)
                throw new RateLimitExceededException("Run limit reached. Try again later.",3600);
            q.addLast(Instant.now());}}
    private CodePlayground find(UUID owner,UUID id){
        return repo.findByIdAndOwnerIdAndDeletedAtIsNull(id,owner)
            .orElseThrow(()->new ResourceNotFoundException("Playground not found"));}
    private void validate(PlaygroundRequest r){
        if(r.code()==null||r.code().isBlank())
            throw new IllegalArgumentException("Code is required");
        if(r.code().length()>MAX_CODE)
            throw new IllegalArgumentException("Code too large (max "+MAX_CODE+" characters)");
        if(r.stdin()!=null&&r.stdin().length()>MAX_STDIN)
            throw new IllegalArgumentException("Input too large (max "+MAX_STDIN+" characters)");
        String lang=r.language()==null?"":r.language().trim().toLowerCase(Locale.ROOT);
        if(LANGUAGES.stream().noneMatch(l->l.id().equals(lang)))
            throw new IllegalArgumentException("Unsupported language: "+lang);
        String v=r.visibility()==null||r.visibility().isBlank()?"PRIVATE"
            :r.visibility().trim().toUpperCase(Locale.ROOT);
        if(!v.equals("PUBLIC")&&!v.equals("PRIVATE"))
            throw new IllegalArgumentException("Visibility must be PUBLIC or PRIVATE");}
    private void apply(CodePlayground p,PlaygroundRequest r){
        p.setTitle(r.title().trim());
        p.setLanguage(r.language().trim().toLowerCase(Locale.ROOT));
        p.setCode(r.code());
        p.setStdin(r.stdin()==null||r.stdin().isEmpty()?null:r.stdin());
        p.setVisibility(r.visibility()==null||r.visibility().isBlank()?"PRIVATE"
            :r.visibility().trim().toUpperCase(Locale.ROOT));}
    private String newSlug(){
        for(int i=0;i<20;i++){StringBuilder b=new StringBuilder();
            for(int j=0;j<16;j++)b.append(SLUG_CHARS[random.nextInt(SLUG_CHARS.length)]);
            if(!repo.existsByShareSlug(b.toString()))return b.toString();}
        throw new IllegalStateException("Could not allocate share slug");}
    private PlaygroundDto dto(CodePlayground p){
        return new PlaygroundDto(p.getId(),p.getTitle(),p.getLanguage(),p.getCode(),p.getStdin(),
            p.getVisibility(),p.getShareSlug(),p.getCreatedAt(),p.getUpdatedAt());}

    private static final List<LanguageDto> LANGUAGES=List.of(
      new LanguageDto("java","Java",
        "public class Main {\n    public static void main(String[] args) {\n        System.out.println(\"Hello, VEYRA!\");\n    }\n}\n"),
      new LanguageDto("python","Python","print(\"Hello, VEYRA!\")\n"),
      new LanguageDto("javascript","JavaScript","console.log(\"Hello, VEYRA!\");\n"),
      new LanguageDto("typescript","TypeScript","const msg: string = \"Hello, VEYRA!\";\nconsole.log(msg);\n"),
      new LanguageDto("rust","Rust","fn main() {\n    println!(\"Hello, VEYRA!\");\n}\n"),
      new LanguageDto("go","Go","package main\n\nimport \"fmt\"\n\nfunc main() {\n    fmt.Println(\"Hello, VEYRA!\")\n}\n"),
      new LanguageDto("cpp","C++","#include <bits/stdc++.h>\nusing namespace std;\n\nint main() {\n    cout << \"Hello, VEYRA!\" << endl;\n    return 0;\n}\n"),
      new LanguageDto("c","C","#include <stdio.h>\n\nint main(void) {\n    printf(\"Hello, VEYRA!\\n\");\n    return 0;\n}\n"));
}

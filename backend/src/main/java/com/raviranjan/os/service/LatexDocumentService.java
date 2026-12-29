package com.raviranjan.os.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.raviranjan.os.domain.entity.LatexDocument;
import com.raviranjan.os.exception.RateLimitExceededException;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.repository.LatexDocumentRepository;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/** Owner-scoped LaTeX documents. Compilation NEVER runs in this app:
 *  only an isolated external service via LATEX_COMPILE_URL, else an
 *  honest COMING_SOON result. */
@Service
public class LatexDocumentService {
    public record DocumentDto(UUID id,String title,String template,String content,Instant createdAt,Instant updatedAt){}
    public record DocumentRequest(@NotBlank @Size(max=120) String title,
        @Size(max=50) String template,@NotBlank @Size(max=200000) String content){}
    public record TemplateDto(String id,String name,String description,String content){}
    public record CompileResult(String status,boolean configured,String message,String pdfBase64,String log){}

    static final int MAX_DOCUMENTS=100;
    private static final List<Pattern> DANGEROUS=List.of(
        Pattern.compile("\\\\write18\\b",Pattern.CASE_INSENSITIVE),
        Pattern.compile("\\\\(openout|openin|read|write)\\b",Pattern.CASE_INSENSITIVE),
        Pattern.compile("\\\\(input|include|InputIfFileExists)\\s*\\{\\s*(/|\\.\\.|~|[A-Za-z]:)",Pattern.CASE_INSENSITIVE),
        Pattern.compile("\\\\catcode\\b",Pattern.CASE_INSENSITIVE),
        Pattern.compile("\\\\directlua\\b",Pattern.CASE_INSENSITIVE));
    private final LatexDocumentRepository repo;
    private final String compileUrl; private final String compileToken;
    private final ObjectMapper mapper=new ObjectMapper();
    private final Map<UUID,Deque<Instant>> compileHits=new ConcurrentHashMap<>();

    public LatexDocumentService(LatexDocumentRepository repo,
        @Value("${latex.compile.url:${LATEX_COMPILE_URL:}}") String compileUrl,
        @Value("${latex.compile.token:${LATEX_COMPILE_TOKEN:}}") String compileToken){
        this.repo=repo;this.compileUrl=compileUrl==null?"":compileUrl.trim();
        this.compileToken=compileToken==null?"":compileToken.trim();}

    public List<DocumentDto> list(UUID owner){return repo.findByOwnerIdAndDeletedAtIsNullOrderByUpdatedAtDesc(owner).stream().map(this::dto).toList();}
    public DocumentDto get(UUID owner,UUID id){return dto(find(owner,id));}
    @Transactional public DocumentDto create(UUID owner,DocumentRequest r){
        validate(r);
        if(repo.countByOwnerIdAndDeletedAtIsNull(owner)>=MAX_DOCUMENTS)
            throw new IllegalArgumentException("Document limit reached ("+MAX_DOCUMENTS+")");
        LatexDocument d=new LatexDocument();d.setOwnerId(owner);apply(d,r);
        return dto(repo.save(d));}
    @Transactional public DocumentDto update(UUID owner,UUID id,DocumentRequest r){
        validate(r);LatexDocument d=find(owner,id);apply(d,r);return dto(repo.save(d));}
    @Transactional public void delete(UUID owner,UUID id){
        LatexDocument d=find(owner,id);d.setDeletedAt(Instant.now());repo.save(d);}
    public List<TemplateDto> templates(){return TEMPLATES;}

    public CompileResult compile(UUID owner,UUID id){
        LatexDocument d=find(owner,id); validateContent(d.getContent());
        if(compileUrl.isBlank())
            return new CompileResult("COMING_SOON",false,
              "PDF compilation is coming soon. Your document is saved; download the .tex file to compile it locally.",null,null);
        checkRate(owner);
        URI uri=compileUri();
        try{
            String body=mapper.writeValueAsString(Map.of("source",d.getContent(),
                "engine","pdflatex","shellEscape",false,"timeoutSeconds",20));
            HttpRequest.Builder b=HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(25))
                .header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
            if(!compileToken.isBlank()) b.header("Authorization","Bearer "+compileToken);
            HttpResponse<String> res=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
                .build().send(b.build(),HttpResponse.BodyHandlers.ofString());
            if(res.body()!=null&&res.body().length()>14_000_000)
                return new CompileResult("FAILED",true,"Compiled output too large.",null,null);
            JsonNode n=mapper.readTree(res.body()==null?"{}":res.body());
            String pdf=n.path("pdfBase64").isTextual()?n.path("pdfBase64").asText():null;
            String log=n.path("log").isTextual()?truncate(n.path("log").asText()):null;
            if(res.statusCode()>=200&&res.statusCode()<300&&pdf!=null&&isPdf(pdf))
                return new CompileResult("SUCCESS",true,"Compiled successfully.",pdf,log);
            String msg=n.path("message").isTextual()?n.path("message").asText():"Compilation failed.";
            return new CompileResult("FAILED",true,msg,null,log);
        }catch(InterruptedException e){Thread.currentThread().interrupt();
            return new CompileResult("FAILED",true,"Compilation interrupted.",null,null);}
        catch(Exception e){return new CompileResult("FAILED",true,
            "Compile service unavailable. Try again later.",null,null);}
    }
    private URI compileUri(){
        String u=compileUrl.endsWith("/compile")?compileUrl:compileUrl.replaceAll("/+$","")+"/compile";
        URI uri=URI.create(u);
        boolean local="localhost".equals(uri.getHost())||"127.0.0.1".equals(uri.getHost());
        if(!"https".equalsIgnoreCase(uri.getScheme())&&!local)
            throw new IllegalStateException("LATEX_COMPILE_URL must be https");
        return uri;}
    private boolean isPdf(String b64){try{byte[] h=Base64.getDecoder().decode(
        b64.substring(0,Math.min(b64.length(),16)));
        return h.length>=4&&h[0]=='%'&&h[1]=='P'&&h[2]=='D'&&h[3]=='F';}catch(Exception e){return false;}}
    private String truncate(String s){return s.length()>20000?s.substring(s.length()-20000):s;}
    private void checkRate(UUID owner){
        Instant cutoff=Instant.now().minus(Duration.ofHours(1));
        Deque<Instant> q=compileHits.computeIfAbsent(owner,k->new ArrayDeque<>());
        synchronized(q){while(!q.isEmpty()&&q.peekFirst().isBefore(cutoff))q.pollFirst();
            if(q.size()>=10)throw new RateLimitExceededException("Compile limit reached. Try again later.",3600);
            q.addLast(Instant.now());}}
    private LatexDocument find(UUID owner,UUID id){return repo.findByIdAndOwnerIdAndDeletedAtIsNull(id,owner)
        .orElseThrow(()->new ResourceNotFoundException("LaTeX document not found"));}
    private void apply(LatexDocument d,DocumentRequest r){d.setTitle(r.title().trim());
        d.setTemplate(r.template()==null||r.template().isBlank()?null:r.template().trim());
        d.setContent(r.content());}
    private void validate(DocumentRequest r){validateContent(r.content());}
    static void validateContent(String c){
        if(c==null||c.isBlank())throw new IllegalArgumentException("Content is required");
        if(c.length()>200000)throw new IllegalArgumentException("Document too large (max 200000 characters)");
        for(Pattern p:DANGEROUS)if(p.matcher(c).find())
            throw new IllegalArgumentException("Document contains a command that is not allowed for safety");}
    private DocumentDto dto(LatexDocument d){return new DocumentDto(d.getId(),d.getTitle(),d.getTemplate(),d.getContent(),d.getCreatedAt(),d.getUpdatedAt());}
    private static final List<TemplateDto> TEMPLATES=List.of(
      new TemplateDto("blank","Blank","Minimal article skeleton",
        "\\documentclass{article}\n\\usepackage[utf8]{inputenc}\n\\title{Untitled}\n\\author{Your Name}\n\\date{\\today}\n\\begin{document}\n\\maketitle\n\nStart writing here.\n\n\\end{document}\n"),
      new TemplateDto("resume","Resume","Clean single-column resume",
        "\\documentclass[11pt]{article}\n\\usepackage[margin=0.7in]{geometry}\n\\usepackage{hyperref}\n\\pagestyle{empty}\n\\begin{document}\n\\begin{center}\n{\\LARGE \\textbf{Your Name}}\\\\\nemail@example.com \\textbar{} github.com/you\n\\end{center}\n\\section*{Experience}\n\\textbf{Role, Company} \\hfill 2024--Present\\\\\nWhat you built and its impact.\n\\section*{Skills}\nJava, Spring Boot, TypeScript, PostgreSQL\n\\section*{Education}\nDegree, University, Year\n\\end{document}\n"),
      new TemplateDto("paper","Paper","Research paper with abstract and references",
        "\\documentclass{article}\n\\usepackage[utf8]{inputenc}\n\\usepackage{hyperref}\n\\title{Paper Title}\n\\author{Your Name}\n\\date{\\today}\n\\begin{document}\n\\maketitle\n\\begin{abstract}\nSummary of the work.\n\\end{abstract}\n\\section{Introduction}\nMotivation and contribution.\n\\section{Method}\nApproach.\n\\section{Results}\nFindings.\n\\section{Conclusion}\nClosing thoughts.\n\\begin{thebibliography}{9}\n\\bibitem{ref} Author, Title, Year.\n\\end{thebibliography}\n\\end{document}\n"));
}

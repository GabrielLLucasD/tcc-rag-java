package br.com.gabriellucas.tcc.rag.query.service;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
@Component
public class PromptTemplate {
 private final String template;
 public PromptTemplate(){try(InputStream in=new ClassPathResource("rag-system-prompt.txt").getInputStream()){template=new String(in.readAllBytes(),StandardCharsets.UTF_8);}catch(IOException e){throw new IllegalStateException("Prompt do sistema ausente",e);}}
 public String render(String question,String context){return template.replace("{{QUESTION}}",question).replace("{{CONTEXT}}",context);}
}

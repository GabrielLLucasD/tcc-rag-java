package br.com.gabriellucas.tcc.rag.query.service;
import static org.assertj.core.api.Assertions.assertThat;
import java.util.*;
import br.com.gabriellucas.tcc.rag.config.RagProperties;
import br.com.gabriellucas.tcc.rag.localmodel.LocalModels;
import br.com.gabriellucas.tcc.rag.retrieval.dto.RetrievedChunk;
import br.com.gabriellucas.tcc.rag.testsupport.TestRagProperties;
import org.junit.jupiter.api.Test;
class ContextBuilderTest {
 @Test void keepsWholeChunksAndLabelsInOrder(){ RagProperties p=TestRagProperties.chunking(350,50); LocalModels m=new LocalModels(){public long[] encode(String s,Tokenizer t){return new long[s.length()];} public String decode(long[] x,Tokenizer t){return "";} public RerankResult rerank(String q,List<Candidate> c){return new RerankResult(List.of(),"m","r");}}; var b=new ContextBuilder(m,p); var a=new RetrievedChunk(UUID.randomUUID(),UUID.randomUUID(),"Texto A","a.pdf",1,1,null,1,1); var c=new RetrievedChunk(UUID.randomUUID(),UUID.randomUUID(),"Texto B","b.pdf",2,2,null,.5,2); var r=b.build("pergunta",List.of(a,c)); assertThat(r.text()).contains("[C1] a.pdf","[C2] b.pdf","Texto A","Texto B"); assertThat(r.chunks()).containsExactly(a,c); }
}

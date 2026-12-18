package br.com.gabriellucas.tcc.rag;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import org.apache.tika.Tika;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.mime.MediaType;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.parser.ParseContext;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DocumentDependenciesTest {
    @Test
    void includesPdfAndHtmlParsersAndExtractsPortugueseText() throws Exception {
        Set<MediaType> types = new AutoDetectParser().getSupportedTypes(new ParseContext());
        assertThat(types).contains(MediaType.application("pdf"), MediaType.text("html"));
        byte[] html = "<html><head><meta charset='UTF-8'></head><body><p>Acessibilidade e alimentação.</p></body></html>"
                .getBytes(StandardCharsets.UTF_8);
        String extracted = new Tika().parseToString(new ByteArrayInputStream(html), new Metadata());
        assertThat(extracted).contains("Acessibilidade e alimentação.").doesNotContain("<p>");
    }
}

package br.com.gabriellucas.tcc.rag.document.service;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

import br.com.gabriellucas.tcc.rag.document.service.TextChunker.Segment;
import org.apache.tika.exception.TikaException;
import org.apache.tika.io.TikaInputStream;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.metadata.TikaCoreProperties;
import org.apache.tika.mime.MediaType;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.parser.pdf.OcrConfig;
import org.apache.tika.parser.pdf.PDFParserConfig;
import org.xml.sax.Attributes;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;
import org.springframework.stereotype.Component;

/**
 * Extração de texto com Tika, restrita aos formatos do experimento (PDF e HTML).
 *
 * <p>O XHTML emitido pelo Tika é percorrido por um handler próprio: no PDF, cada página
 * chega como {@code <div class="page">}, que é a fronteira real gravada no arquivo; no
 * HTML, cada título de nível 1 a 6 abre uma nova seção e o título também fica no texto.
 * Nenhuma página é inventada para HTML. Não há OCR nem remoção de conteúdo por
 * heurística: o texto sai como está, salvo a normalização de espaços e Unicode feita por
 * {@link TextNormalizer}.
 */
@Component
public class DocumentTextExtractor {

    private static final MediaType PDF = MediaType.application("pdf");
    private static final Set<String> HEADING = Set.of("h1", "h2", "h3", "h4", "h5", "h6");
    private static final Set<String> BLOCK_PARAGRAPH = Set.of(
            "p", "div", "section", "article", "blockquote", "pre", "table", "ul", "ol", "dl",
            "address", "figure", "figcaption", "header", "footer", "nav", "main", "aside",
            "html", "body");
    private static final Set<String> BLOCK_LINE = Set.of("li", "tr", "dt", "dd", "hr");
    private static final Set<String> BLOCK_CELL = Set.of("td", "th");
    private static final int SECTION_LIMIT = 255;

    /** Texto por página/seção, com a origem real gravada no arquivo. */
    public List<Segment> extract(byte[] content, MediaType mediaType, String resourceName)
            throws IOException, SAXException, TikaException {
        Objects.requireNonNull(content, "content");
        Objects.requireNonNull(mediaType, "mediaType");
        boolean paged = PDF.equals(mediaType.getBaseType());
        SegmentCollectingHandler handler = new SegmentCollectingHandler(paged);
        Metadata metadata = new Metadata();
        if (resourceName != null && !resourceName.isBlank()) {
            metadata.set(TikaCoreProperties.RESOURCE_NAME_KEY, resourceName);
        }
        ParseContext context = new ParseContext();
        if (paged) {
            PDFParserConfig pdf = new PDFParserConfig();
            OcrConfig ocr = new OcrConfig();
            ocr.setStrategy(OcrConfig.Strategy.NO_OCR);
            pdf.setOcr(ocr);
            context.set(PDFParserConfig.class, pdf);
        }
        try (TikaInputStream stream = TikaInputStream.get(content)) {
            new AutoDetectParser().parse(stream, handler, metadata, context);
        }
        return handler.segments();
    }

    /** Handler SAX que acumula texto por página (PDF) ou por seção de título (HTML). */
    private static final class SegmentCollectingHandler extends DefaultHandler {

        private final boolean paged;
        private final List<Segment> segments = new ArrayList<>();
        private final StringBuilder body = new StringBuilder();
        private final StringBuilder heading = new StringBuilder();
        private int page;
        private String section;
        private boolean inHeading;
        private boolean inHead;

        private SegmentCollectingHandler(boolean paged) {
            this.paged = paged;
        }

        private List<Segment> segments() {
            flush();
            return List.copyOf(segments);
        }

        @Override
        public void startElement(String uri, String localName, String qName, Attributes attributes) {
            String element = elementName(localName, qName);
            if ("head".equals(element)) {
                // Cabeçalho HTML é metadado (título, scripts, folhas de estilo), não texto
                // do documento; nenhum script ou HTML do arquivo é executado ou renderizado.
                inHead = true;
                return;
            }
            if (inHead) {
                return;
            }
            if (paged && "div".equals(element) && "page".equals(attribute(attributes, "class"))) {
                flush();
                page++;
                return;
            }
            if (HEADING.contains(element)) {
                flush();
                inHeading = true;
                return;
            }
            if ("br".equals(element)) {
                body.append('\n');
            }
        }

        @Override
        public void characters(char[] characters, int start, int length) {
            if (inHead) {
                return;
            }
            if (inHeading) {
                heading.append(characters, start, length);
            } else {
                body.append(characters, start, length);
            }
        }

        @Override
        public void endElement(String uri, String localName, String qName) {
            String element = elementName(localName, qName);
            if ("head".equals(element)) {
                inHead = false;
                return;
            }
            if (inHead) {
                return;
            }
            if (HEADING.contains(element)) {
                endHeading();
            } else if (BLOCK_PARAGRAPH.contains(element)) {
                body.append("\n\n");
            } else if (BLOCK_LINE.contains(element)) {
                body.append('\n');
            } else if (BLOCK_CELL.contains(element)) {
                body.append(' ');
            }
        }

        private void endHeading() {
            inHeading = false;
            String title = TextNormalizer.normalize(heading.toString());
            heading.setLength(0);
            if (title.isEmpty()) {
                return;
            }
            // O título pertence à nova seção e também fica no texto recuperável.
            section = truncate(title);
            body.append(title).append("\n\n");
        }

        private void flush() {
            String text = TextNormalizer.normalize(body.toString());
            body.setLength(0);
            if (!text.isBlank()) {
                segments.add(new Segment(text, paged && page > 0 ? page : null, section));
            }
        }

        private static String elementName(String localName, String qName) {
            String name = localName == null || localName.isEmpty() ? qName : localName;
            return name == null ? "" : name.toLowerCase(Locale.ROOT);
        }

        private static String attribute(Attributes attributes, String name) {
            String value = attributes == null ? null : attributes.getValue(name);
            return value == null ? null : value.trim();
        }

        private static String truncate(String title) {
            return title.length() <= SECTION_LIMIT ? title : title.substring(0, SECTION_LIMIT);
        }
    }
}

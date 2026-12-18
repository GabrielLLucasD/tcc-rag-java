package br.com.gabriellucas.tcc.rag.corpus.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Sort;

import br.com.gabriellucas.tcc.rag.corpus.dto.CorpusResponse;
import br.com.gabriellucas.tcc.rag.corpus.entity.Corpus;
import br.com.gabriellucas.tcc.rag.corpus.repository.CorpusRepository;
import br.com.gabriellucas.tcc.rag.shared.error.ResourceNotFoundException;

class CorpusServiceTest {

    private final CorpusRepository repository = mock(CorpusRepository.class);
    private final CorpusService service = new CorpusService(repository);

    @Test
    void listsCorporaRequestingOrderByIdAndMappingToDto() {
        List<Corpus> corpora = List.of(
                corpus("astronomia", "Astronomia", "Descricao A"),
                corpus("acessibilidade", "Acessibilidade digital", "Descricao B"));
        when(repository.findAll(any(Sort.class))).thenReturn(corpora);

        List<CorpusResponse> result = service.list();

        assertThat(result).containsExactly(
                new CorpusResponse("astronomia", "Astronomia", "Descricao A"),
                new CorpusResponse("acessibilidade", "Acessibilidade digital", "Descricao B"));

        ArgumentCaptor<Sort> sortCaptor = ArgumentCaptor.forClass(Sort.class);
        verify(repository).findAll(sortCaptor.capture());
        assertThat(sortCaptor.getValue().getOrderFor("id").getDirection())
                .isEqualTo(Sort.Direction.ASC);
    }

    @Test
    void getRequiredReturnsCorpusWhenPresent() {
        Corpus corpus = corpus("astronomia", "Astronomia", "Descricao");
        when(repository.findById("astronomia")).thenReturn(Optional.of(corpus));

        assertThat(service.getRequired("astronomia")).isSameAs(corpus);
    }

    @Test
    void getRequiredThrowsNotFoundWhenAbsent() {
        when(repository.findById("inexistente")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getRequired("inexistente"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Corpus não encontrado: inexistente");
    }

    private static Corpus corpus(String id, String name, String description) {
        Corpus corpus = mock(Corpus.class);
        when(corpus.getId()).thenReturn(id);
        when(corpus.getName()).thenReturn(name);
        when(corpus.getDescription()).thenReturn(description);
        return corpus;
    }
}
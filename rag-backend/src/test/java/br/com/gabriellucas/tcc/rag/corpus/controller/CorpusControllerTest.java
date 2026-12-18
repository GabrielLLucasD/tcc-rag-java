package br.com.gabriellucas.tcc.rag.corpus.controller;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import br.com.gabriellucas.tcc.rag.corpus.dto.CorpusResponse;
import br.com.gabriellucas.tcc.rag.corpus.service.CorpusService;
import br.com.gabriellucas.tcc.rag.shared.error.GlobalExceptionHandler;

class CorpusControllerTest {

    private final CorpusService service = mock(CorpusService.class);
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new CorpusController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void listKeepsPreviousContractWithIdsInContractOrder() throws Exception {
        when(service.list()).thenReturn(List.of(
                new CorpusResponse("acessibilidade", "Acessibilidade digital", "eMAG."),
                new CorpusResponse("alimentacao", "Alimentacao", "Guia Alimentar."),
                new CorpusResponse("astronomia", "Astronomia", "Cadernos de Astronomia.")));

        mockMvc.perform(get("/api/corpora"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[0].id").value("acessibilidade"))
                .andExpect(jsonPath("$[0].name").value("Acessibilidade digital"))
                .andExpect(jsonPath("$[0].description").value("eMAG."))
                .andExpect(jsonPath("$[1].id").value("alimentacao"))
                .andExpect(jsonPath("$[1].name").value("Alimentacao"))
                .andExpect(jsonPath("$[2].id").value("astronomia"))
                .andExpect(jsonPath("$[2].name").value("Astronomia"));
    }
}
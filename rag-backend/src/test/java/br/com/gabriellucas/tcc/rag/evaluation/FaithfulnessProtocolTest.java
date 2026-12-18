package br.com.gabriellucas.tcc.rag.evaluation;

import static org.assertj.core.api.Assertions.*;
import org.junit.jupiter.api.Test;

class FaithfulnessProtocolTest {
    @Test void calculatesScoreFromClaimsRatherThanTrustingModelScore() {
        var scored=FaithfulnessProtocol.parse("""
            {"claims":[
              {"statement":"A Terra orbita o Sol.","verdict":"SUPPORTED","evidence":"A Terra orbita o Sol.","reason":"Explícito"},
              {"statement":"A Lua é uma estrela.","verdict":"CONTRADICTED","evidence":"A Lua é um satélite.","reason":"Categoria incompatível"},
              {"statement":"Há vida em Marte.","verdict":"UNSUPPORTED","evidence":"","reason":"Ausente"}
            ]}
            ""","A Terra orbita o Sol.\nA Lua é um satélite.");
        assertThat(scored.score()).isCloseTo(1.0/3,within(1e-10));
        assertThat(scored.supported()).isEqualTo(1);
    }
    @Test void noClaimsDoesNotReceivePerfectScore() {
        assertThat(FaithfulnessProtocol.parse("{\"claims\":[]}","texto").score()).isNull();
    }
    @Test void inventedEvidenceAndMalformedOutputAreRejected() {
        assertThatIllegalArgumentException().isThrownBy(() -> FaithfulnessProtocol.parse("""
            {"claims":[{"statement":"X","verdict":"SUPPORTED","evidence":"texto inventado","reason":"sim"}]}
            ""","texto real"));
        assertThatIllegalArgumentException().isThrownBy(() -> FaithfulnessProtocol.parse("{\"claims\":[", "texto"));
        assertThatIllegalArgumentException().isThrownBy(() -> FaithfulnessProtocol.parse("{}", "texto"));
    }
    @Test void whitespaceInLiteralEvidenceCanDiffer() {
        var result=FaithfulnessProtocol.parse("""
            {"claims":[{"statement":"A Terra orbita o Sol.","verdict":"SUPPORTED","evidence":"A Terra orbita o Sol.","reason":"Explícito"}]}
            ""","A Terra\norbita o Sol.");
        assertThat(result.score()).isEqualTo(1);
    }
}

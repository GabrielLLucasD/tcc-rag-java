# Experimento com 150 perguntas

Execute `python reproduzir.py` neste diretório para repetir a análise sobre os arquivos de `dados/`. O script usa apenas as dependências de `requirements-analise.txt`. As versões de todos os pacotes do ambiente da coleta estão em `requirements-execucao.txt`.

| Arquivo em dados/ | Registros | Unidade |
| --- | ---: | --- |
| recuperacao-final.jsonl | 600 | Pergunta e estratégia, com tempos de recuperação e reordenação em milissegundos |
| respostas-final.jsonl | 900 | Pergunta e condição, com abstenção, duração e uso de tokens |
| avaliacoes-final.jsonl | 1.500 | Nota ou estado da avaliação de fidelidade ou cobertura |
| chamadas-juiz.jsonl | 3.130 | Chamada individual ao avaliador, com consumo e duração |

O tempo de chamada medido pelo cliente está em segundos em `elapsed_s`. A duração nativa do Ollama fica em nanossegundos em `response.total_duration`. Os campos de tempo das buscas ficam em `result`. A recuperação total inclui a parcela `rerankMs`. Uma nota ausente não é convertida em zero na análise de fidelidade.

## Scripts de pesquisa

Os scripts foram desenvolvidos para Windows com Ubuntu no WSL, PostgreSQL em Docker e Ollama local. Os caminhos pessoais foram substituídos por caminhos relativos e comandos disponíveis no PATH. Os hashes dos manifestos identificam os arquivos originais da coleta.

- `montar_banco.py`, `banco_alimentacao.py` e `banco_acessibilidade.py` registram a montagem do banco a partir dos textos extraídos localmente. A versão de consulta está no [Zenodo](https://doi.org/10.5281/zenodo.25141579).
- `recuperar_final.py`, `gerar_final.py` e `avaliar_final.py` registram as três etapas de coleta. A avaliação usa `juiz_duas_etapas.py`. Os scripts de piloto, incluindo `continuar_final.py`, documentam tentativas anteriores com outros modelos.
- A nova coleta requer os PDFs identificados em `configuracao/verificacao-fontes.json`, o banco interno com trechos integrais em `perguntas-congeladas.jsonl`, os itens do piloto, os tokenizadores e os modelos. Esses arquivos locais não acompanham a exportação numérica. Os scripts de coleta escrevem no diretório atual e não usam os dados reduzidos como entradas.
- `analisar.py` e `resumir_geracao.py` são chamados por `reproduzir.py`. Para consultar os resultados diretamente, abra o [relatório](resultados/RESULTADOS-COLETA.md).

# Recuperação da informação em sistemas RAG

**Um Estudo Sobre o Impacto de Diferentes Estratégias de Recuperação da Informação em Sistemas RAG**

Gabriel Lucas Diniz Alves · Sistemas de Informação · PUC Minas, Contagem · 2026

Em um sistema RAG, a busca escolhe os trechos que o modelo usa para responder. Este trabalho investigou se buscas mais complexas aumentam a proporção de afirmações apoiadas por esses trechos. O experimento comparou quatro estratégias nas mesmas 150 perguntas, distribuídas entre astronomia, alimentação e acessibilidade digital.

[Dados e resultados](experimento/coleta-25-10/resultados/RESULTADOS-COLETA.md) · [Banco de perguntas no Zenodo](https://doi.org/10.5281/zenodo.25141579) · [API Java](rag-backend/README.md)

## Resultados

O BM25 apresentou o menor tempo mediano de recuperação nas três bases. A busca híbrida com reordenação levou entre 18,3 e 21,0 segundos por consulta nas medianas das três bases. Após a correção de Holm, a análise das 130 perguntas com quatro notas válidas não detectou diferenças significativas de fidelidade. A equivalência entre estratégias permanece em aberto.

![Fidelidade por estratégia e base documental](experimento/coleta-25-10/resultados/fidelidade-por-base.png)

A fidelidade mede o apoio das afirmações no contexto fornecido. A cobertura mede quantos pontos esperados aparecem na resposta. Das 600 respostas das quatro estratégias, 563 receberam nota de fidelidade. A cobertura foi avaliada nas 900 respostas, incluindo os controles com contexto vazio e com passagens de referência.

## Como conferir os números

Use Python 3.12 em um ambiente virtual. Na raiz do projeto, com o ambiente ativado, execute os comandos abaixo.

```bash
python -m pip install -r experimento/coleta-25-10/requirements-analise.txt
python experimento/coleta-25-10/reproduzir.py
python experimento/coleta-25-10/verificar_analise.py
```

O primeiro script calcula as medianas de recuperação, repete a análise estatística em um diretório temporário e compara os resultados com os arquivos salvos. O segundo verifica a implementação com dados sintéticos. Os dois funcionam sem baixar os modelos ou instalar o banco de dados.

## Organização do experimento

- [Backend](rag-backend) em Java e Spring Boot com PostgreSQL, pgvector, Lucene, BGE-M3 e reordenação por BGE-reranker-v2-m3.
- [Coleta e avaliação](experimento/coleta-25-10) em Python. O gerador foi o Qwen3 1.7B e o avaliador foi o Qwen3 4B Instruct 2507. Os dois pertencem à mesma família e a avaliação não passou por validação humana independente.
- [Configuração usada na coleta](experimento/coleta-25-10/configuracao) com parâmetros, versões e identificadores dos modelos. Os valores de desenvolvimento da API Java podem diferir dos usados pelos scripts finais.
- [Registros numéricos](experimento/coleta-25-10/dados) das consultas, gerações, avaliações e chamadas ao avaliador. Os identificadores permitem agrupar as observações por pergunta.
- [Relatórios e tabelas](experimento/coleta-25-10/resultados) com estatísticas descritivas, tempos, uso de tokens e as 22 comparações planejadas.

## Dados e limites de reprodução

O [banco de 150 perguntas](https://doi.org/10.5281/zenodo.25141579) inclui respostas de referência, pontos obrigatórios e localização das evidências. As perguntas foram elaboradas com auxílio do Codex e revisadas pelo autor.

A versão pública permite refazer a análise das notas e dos tempos. Para repetir a geração e julgar novamente as respostas é necessário obter as fontes, reconstruir os trechos de apoio, preparar os modelos e configurar a infraestrutura local. Os registros numéricos omitem os textos dos documentos, prompts preenchidos, respostas e justificativas do avaliador. Os PDFs, pesos e credenciais locais ficam fora do repositório.

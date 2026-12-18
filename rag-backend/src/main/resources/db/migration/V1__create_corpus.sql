CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE corpus (
    id VARCHAR(32) PRIMARY KEY,
    name VARCHAR(160) NOT NULL,
    description TEXT NOT NULL
);

INSERT INTO corpus (id, name, description) VALUES
('astronomia', 'Astronomia', 'Três artigos selecionados de Cadernos de Astronomia, volume 5, número 2, 2024.'),
('alimentacao', 'Alimentação', 'Guia Alimentar para a População Brasileira, segunda edição, 2014, completo.'),
('acessibilidade', 'Acessibilidade digital', 'eMAG, versão 3.1, abril de 2014.');

-- O cadastro não representa ingestão: os documentos ainda precisam ser importados.
-- A tabela de embeddings será criada quando modelo e dimensão forem definidos.

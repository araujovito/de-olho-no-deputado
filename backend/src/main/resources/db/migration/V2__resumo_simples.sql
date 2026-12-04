-- Frase em linguagem simples sobre o que um projeto propoe, escrita pelo projeto a partir
-- da ementa oficial. Fica em tabela propria, separada do dado da Camara: o que e oficial
-- e o que e nosso nunca se misturam na mesma coluna.
-- O conteudo vem do arquivo versionado resumos-simples.tsv, recarregado a cada subida.
create table resumo_simples (
    proposicao_id bigint primary key,
    texto         text not null
);

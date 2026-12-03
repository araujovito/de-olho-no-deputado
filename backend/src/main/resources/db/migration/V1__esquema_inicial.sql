-- Esquema inicial. Nomes em portugues porque o dominio (cota, glosa, legislatura) e brasileiro
-- e traduzir criaria um segundo vocabulario para quem confere com a fonte oficial.

create table deputado (
    id                  bigint primary key,          -- id da Camara, nao geramos o nosso
    nome                text        not null,        -- nome parlamentar
    nome_civil          text,
    partido             text,
    uf                  char(2)     not null,
    foto_url            text,
    email               text,
    situacao            text,                        -- Exercicio, Licenca, Fim de Mandato...
    condicao_eleitoral  text,                        -- Titular ou Suplente
    em_exercicio        boolean     not null default false,
    atualizado_em       timestamptz not null default now()
);

-- Periodos em que o deputado esteve de fato no exercicio do mandato nesta legislatura.
-- Sem isto, a participacao em votacoes de um suplente que assumiu em outubro seria
-- medida contra o ano inteiro.
create table mandato_periodo (
    deputado_id bigint not null references deputado (id) on delete cascade,
    inicio      date   not null,
    fim         date,                                -- nulo = segue em exercicio
    primary key (deputado_id, inicio)
);

-- Um "recorte" e um mes de despesas de um deputado, exatamente como a Camara devolveu.
create table recorte_despesa (
    deputado_id     bigint      not null references deputado (id) on delete cascade,
    ano             smallint    not null,
    mes             smallint    not null check (mes between 1 and 12),
    importado_em    timestamptz not null default now(),
    conferido_em    timestamptz not null default now(),
    total_registros integer     not null,
    hash_conteudo   text        not null,            -- sha-256 do arquivo cru
    arquivo_cru     text,                            -- chave do objeto no S3
    primary key (deputado_id, ano, mes)
);

create table despesa (
    id                   bigserial primary key,
    deputado_id          bigint        not null,
    ano                  smallint      not null,
    mes                  smallint      not null,
    -- A API nao tem identificador unico por lancamento (parcelas e estornos repetem
    -- codDocumento), entao a chave natural e a posicao dentro do recorte.
    posicao              integer       not null,
    tipo_despesa         text          not null,     -- texto original da Camara
    categoria            text          not null,     -- agrupamento em linguagem simples
    fornecedor_nome      text,
    fornecedor_chave     text,                       -- CNPJ, ou hash do CPF
    fornecedor_documento text,                       -- CNPJ completo, ou CPF mascarado
    tipo_documento       text,
    numero_documento     text,
    cod_documento        text,
    data_documento       date,
    valor_documento      numeric(14, 2) not null,
    valor_glosa          numeric(14, 2) not null,
    valor_liquido        numeric(14, 2) not null,    -- normalizado (ver docs/conciliacao.md)
    valor_liquido_api    numeric(14, 2) not null,    -- como veio, para auditoria
    url_documento        text,
    unique (deputado_id, ano, mes, posicao),
    foreign key (deputado_id, ano, mes)
        references recorte_despesa (deputado_id, ano, mes) on delete cascade
);
create index despesa_periodo_idx on despesa (ano, mes);
create index despesa_fornecedor_idx on despesa (fornecedor_chave);

-- O roteiro previa uma tabela Fornecedor com totais. Total guardado em tabela precisa
-- ser recalculado a cada importacao e pode sair de sincronia; uma view nao pode.
create view fornecedor as
select fornecedor_chave          as chave,
       max(fornecedor_nome)      as nome,
       max(fornecedor_documento) as documento,
       sum(valor_liquido)        as total_recebido,
       count(*)                  as quantidade_notas
from despesa
where fornecedor_chave is not null
group by fornecedor_chave;

create table proposicao (
    id                bigint primary key,
    sigla_tipo        text    not null,
    numero            integer not null,
    ano               integer not null,
    ementa            text,
    data_apresentacao date,
    situacao          text,
    url               text
);

create table proposicao_autor (
    proposicao_id bigint  not null references proposicao (id) on delete cascade,
    deputado_id   bigint  not null references deputado (id) on delete cascade,
    ordem         integer,
    primary key (proposicao_id, deputado_id)
);
create index proposicao_autor_deputado_idx on proposicao_autor (deputado_id);

-- So votacoes nominais do Plenario: sao as unicas em que o voto de cada deputado fica registrado.
create table votacao (
    id                 text primary key,             -- ex.: 2532113-40
    data               date      not null,
    data_hora          timestamp,
    descricao          text      not null,           -- texto oficial do resultado
    tipo               text      not null,           -- classificacao nossa: texto principal, destaque...
    aprovada           boolean,
    votos_sim          integer   not null default 0,
    votos_nao          integer   not null default 0,
    votos_outros       integer   not null default 0,
    proposicao_id      bigint,
    proposicao_titulo  text,                         -- ex.: PL 1234/2024
    proposicao_ementa  text,
    temas_consultados  boolean   not null default false
);
create index votacao_data_idx on votacao (data desc);

create table votacao_tema (
    votacao_id text not null references votacao (id) on delete cascade,
    tema       text not null,
    primary key (votacao_id, tema)
);
create index votacao_tema_tema_idx on votacao_tema (tema);

create table voto (
    votacao_id  text   not null references votacao (id) on delete cascade,
    deputado_id bigint not null references deputado (id) on delete cascade,
    voto        text   not null,                     -- Sim, Nao, Abstencao, Obstrucao, Art. 17
    partido     text,                                -- partido no dia do voto
    primary key (votacao_id, deputado_id)
);
create index voto_deputado_idx on voto (deputado_id);

-- Uma linha por execucao da ingestao; as tarefas da fila somam nos contadores.
create table sincronizacao (
    id                bigserial primary key,
    origem            text        not null,          -- agendada ou manual
    iniciada_em       timestamptz not null default now(),
    concluida_em      timestamptz,
    tarefas_total     integer     not null default 0,
    tarefas_feitas    integer     not null default 0,
    registros_novos   integer     not null default 0,
    registros_alterados integer   not null default 0,
    erros             integer     not null default 0,
    ultimo_erro       text
);

-- O que estava em votacao (texto oficial da abertura), quando a Camara informa.
alter table votacao add column objeto text;

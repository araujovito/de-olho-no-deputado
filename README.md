# De Olho no Deputado

[![CI](https://github.com/araujovito/de-olho-no-deputado/actions/workflows/ci.yml/badge.svg)](https://github.com/araujovito/de-olho-no-deputado/actions/workflows/ci.yml)

Digitar o nome de um deputado federal do Rio de Janeiro e, em 30 segundos, entender quanto
ele gastou da cota parlamentar, com o quê, e como votou. Em português simples, com a fonte
oficial ao lado de cada número.

Projeto independente. Não é site de acusação e não é partidário: gasto alto não é
irregularidade, e não existe ranking de "bom" ou "ruim", só fatos com fonte.

> **Situação:** roda completo na máquina local com dados reais da Câmara. Ainda não está
> publicado na internet: a infraestrutura AWS está escrita em `infra/`, mas não foi
> aplicada em nenhuma conta (veja [docs/deploy-aws.md](docs/deploy-aws.md)).

## O que tem

- **Gastos**: quanto a bancada do RJ gastou em um mês ou ano, deputado por deputado, com
  o limite da cota ao lado. Busca por nome ou partido, filtro por tipo de gasto.
- **Perfil do deputado**: total do mês e do ano, gasto por categoria, maiores notas com
  link para o documento original, fornecedores que mais receberam, participação em
  votações e projetos apresentados.
- **Votações**: as votações nominais do Plenário, com o que estava sendo decidido, o
  resumo oficial do projeto e o voto de cada deputado do Rio. Filtro por assunto.
- **Comparar**: 2 ou 3 deputados lado a lado, com link compartilhável.
- **Seguir**: lista guardada só no navegador, sem cadastro, com aviso quando o gasto do
  mês fica acima da média da bancada.
- **Como funciona**: fontes, regras de cálculo, limites e o diário das atualizações.

## Rodar

Precisa só de Docker.

```sh
docker compose up -d --build --wait
```

- Site: http://127.0.0.1:3100
- API: http://127.0.0.1:8796/api/meta

Na primeira subida o banco está vazio e a aplicação busca a legislatura inteira na Câmara
(57 deputados, desde fevereiro de 2023). Leva perto de 40 minutos, porque as chamadas são
espaçadas de propósito. Os deputados aparecem no primeiro minuto; o andamento fica em
http://127.0.0.1:8796/api/sincronizacoes e na página "Como funciona". Depois disso, a
atualização é diária, de madrugada.

`docker compose down` encerra e mantém os dados. `docker compose down -v` apaga tudo.

## Arquitetura

```mermaid
flowchart TD
    U[Celular ou computador] --> F[Next.js + Tailwind<br/>páginas renderizadas no servidor]
    F -->|REST / JSON| B[Java 21 + Spring Boot<br/>API só de leitura]
    B --> P[(PostgreSQL<br/>deputados, despesas, votos, projetos)]
    B --> R[(Redis<br/>cache de ranking e perfil)]

    subgraph Ingestão diária
        A[Agendador] -->|enfileira tarefas| Q[[SQS]]
        Q --> W[Trabalhador]
        W -->|lê| C[API e arquivos da Câmara]
        W -->|cópia fiel da resposta| S[(S3)]
        W -->|normaliza e grava| P
        W -->|invalida só o que mudou| R
    end
```

| Peça | Escolha | Papel |
|---|---|---|
| Backend | Java 21, Spring Boot 3.5, JDBC | API REST, regras, agregações em SQL |
| Banco | PostgreSQL 17, Flyway | Modelo relacional versionado |
| Cache | Redis | Ranking e perfil, invalidados por deputado |
| Fila | AWS SQS | Ingestão em segundo plano, com repetição e fila de descarte |
| Arquivos | AWS S3 | Respostas cruas da Câmara, para auditar e reprocessar |
| Frente | Next.js 16, React 19, Tailwind 4, Recharts | Mobile primeiro, funciona sem JavaScript nas telas principais |
| Testes | JUnit 5, Mockito, Testcontainers | Unitários e integração com as peças de verdade |
| CI | GitHub Actions | Testes do backend, tipos e build da frente |

Localmente, SQS e S3 rodam no LocalStack. O código é o mesmo; muda uma variável de ambiente.

## A parte mais difícil: fazer o total bater

A soma do campo `valorLiquido` da API não bate com o total que a Câmara mostra no próprio
site: a API devolve os reembolsos com o sinal trocado. Para um deputado, em junho de
2026, a soma direta dava R$ -10.427,56 e o site da Câmara mostrava R$ 18.836,98.

A regra que resolve, a conferência contra o arquivo anual oficial e o que ela ainda não
cobre estão em [docs/conciliacao.md](docs/conciliacao.md). As demais decisões, incluindo
onde o resultado difere do roteiro inicial, estão em [docs/decisoes.md](docs/decisoes.md).

## Testes

```sh
ferramentas/testar.sh
```

Roda tudo em container, sem precisar de Java instalado. São 59 testes unitários e 9 de
integração.

- `DespesaDaCamaraTest`: a regra do sinal, a máscara de CPF, a recusa de valor ausente.
- `CamaraClientTest`: paginação, repetição com espera crescente, recusa de link de
  paginação que aponte para fora da API oficial.
- `RegrasTest`: categorias, tipos de votação e períodos de mandato, com textos reais.
- `ApiControllerTest` (Mockito): validação de entrada e códigos de resposta.
- `IngestaoIT` (Testcontainers): a ingestão de ponta a ponta com PostgreSQL, Redis, SQS e
  S3 de verdade. Só a Câmara é simulada. Cobre primeira carga, repetição sem duplicar,
  nota nova derrubando o cache e a Câmara fora do ar sem perda de dados.

## API

Só leitura. Parâmetro inválido devolve 400 com uma frase dizendo o que corrigir.

| Rota | O que devolve |
|---|---|
| `GET /api/meta` | UF, limite da cota, período disponível, categorias, assuntos |
| `GET /api/deputados?busca=` | Deputados da bancada |
| `GET /api/ranking?ano=&mes=&categoria=&ordem=` | Gasto por deputado no período |
| `GET /api/deputados/{id}?ano=&mes=` | Perfil completo |
| `GET /api/deputados/{id}/despesas?ano=&mes=&categoria=&pagina=` | Notas, paginadas |
| `GET /api/deputados/{id}/votos?tema=&tipo=&pagina=` | Votos do deputado |
| `GET /api/deputados/{id}/proposicoes?pagina=` | Projetos apresentados |
| `GET /api/votacoes?tema=&tipo=&de=&ate=&pagina=` | Votações nominais do Plenário |
| `GET /api/votacoes/{id}` | Uma votação e o voto de cada deputado do RJ |
| `GET /api/comparar?ids=1,2,3&ano=` | Comparação lado a lado |
| `GET /api/sincronizacoes` | Diário das últimas atualizações |

## Fontes

- [API de Dados Abertos da Câmara dos Deputados](https://dadosabertos.camara.leg.br/swagger/api.html): deputados e despesas.
- [Arquivos anuais da Câmara](https://dadosabertos.camara.leg.br/swagger/api.html#staticfile): votações, votos e proposições.
- [Página da cota parlamentar](https://www.camara.leg.br/cota-parlamentar/): limite mensal por UF.

Referência de qualidade: [Siga o Gasto](https://siga-o-gasto.com.br), que organiza os
documentos da cota do país inteiro para quem faz análise. Este projeto mira outro
público: o eleitor, no celular, querendo saber do deputado dele.

## Limites conhecidos

- Só deputados federais do RJ e só a 57ª legislatura (desde fevereiro de 2023).
- Os meses mais recentes mudam: notas chegam com atraso e passam por conferência.
- O limite da cota é copiado à mão da página da Câmara, que não o publica como dado.
- O site mostra o resumo oficial de cada projeto, não uma explicação do que ele muda na prática.
  A API traz também uma frase em palavras simples para parte dos projetos (33 hoje), que só
  reescreve a ementa; a tela ainda não a exibe.
- Ausência justificada em votação aparece igual a qualquer outra ausência.

## Estrutura

```
backend/      API e ingestão (Java, Spring Boot)
frontend/     Site (Next.js)
docs/         Conciliação dos totais, decisões e guia de publicação
ferramentas/  Scripts de teste e de conferência contra o arquivo oficial
infra/        Infraestrutura AWS em Terraform (ainda não aplicada)
compose.yaml      Ambiente local completo
compose.aws.yaml  Produção em uma instância EC2
```

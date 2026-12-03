# Publicação na AWS

**Situação: não executado.** Este guia descreve o caminho; nenhum recurso foi criado em
nenhuma conta. O ambiente local (`docker compose up`) usa o LocalStack no lugar de SQS e
S3, com o mesmo código que rodaria na AWS.

## O que muda entre o local e a AWS

A aplicação lê tudo de variáveis de ambiente. A diferença está só nelas:

| Variável | Local | AWS |
|---|---|---|
| `DEOLHO_AWS_ENDPOINT` | `http://aws:4566` (LocalStack) | vazia: usa os serviços reais |
| `DEOLHO_INGESTAO_CRIAR_RECURSOS` | `true` | `false`: fila e bucket são criados fora da aplicação |
| `DEOLHO_INGESTAO_CARGA_INICIAL` | `true` | `true` só na primeira subida |
| `DEOLHO_INGESTAO_TOKEN_INTERNO` | `token-local` | segredo no SSM Parameter Store |
| `DEOLHO_INGESTAO_SAL_CPF` | `sal-local` | segredo no SSM Parameter Store |
| Credenciais AWS | falsas, fixas no código | papel (role) da instância; nenhuma chave em arquivo |

## Desenho de menor custo

```mermaid
flowchart LR
    U[Navegador] --> CF[CloudFront + certificado]
    CF --> EC2
    subgraph EC2[Uma instância EC2 pequena · Docker Compose]
        F[Next.js] --> B[Spring Boot]
        B --> P[(PostgreSQL)]
        B --> R[(Redis)]
    end
    B --> SQS[[SQS: ingestão + descarte]]
    B --> S3[(S3: arquivos crus)]
```

- **Uma instância EC2** rodando o mesmo `compose.yaml`, sem o serviço `aws`. PostgreSQL e
  Redis em container na própria instância: para este volume (dezenas de milhares de
  linhas, leitura cacheada) RDS e ElastiCache seriam custo sem necessidade.
- **SQS**: duas filas padrão, `deolho-ingestao` (tempo de visibilidade de 600 s) e
  `deolho-ingestao-descarte`.
- **S3**: um bucket privado, com bloqueio de acesso público ligado.
- **Papel da instância** com permissão só para essas duas filas e esse bucket.
- **CloudFront** na frente, para HTTPS e cache das páginas.

Volume do SQS: perto de 2.700 mensagens na carga inicial e cerca de 230 por dia depois.

## Antes de criar qualquer coisa

1. Criar um alarme de cobrança (AWS Budgets) com limite baixo e aviso por e-mail.
2. Conferir na página de preços o que a conta tem de gratuito hoje. As regras do nível
   gratuito mudam e dependem da data de criação da conta; os valores citados no roteiro
   precisam ser verificados na conta real.
3. Backup: `pg_dump` diário para o mesmo bucket. Em último caso o banco é reconstruível,
   porque tudo vem de fonte pública.

## Passos

1. Criar bucket, filas e papel (console, CLI ou Terraform).
2. Subir a instância com Docker, clonar o repositório, criar um `.env` com as variáveis
   da coluna "AWS" e os segredos lidos do Parameter Store.
3. `docker compose up -d --build db redis backend frontend` (sem o serviço `aws`).
4. Acompanhar a carga inicial em `/api/sincronizacoes`.
5. Apontar o CloudFront para a porta da frente e configurar `DEOLHO_SITE_URL` com o
   endereço público.
6. Fechar a porta da API para a internet: só a frente fala com ela.

## O que falta decidir

- Domínio próprio ou o endereço do CloudFront.
- Se o job diário fica no agendador interno ou passa a ser acionado de fora
  (EventBridge Scheduler chamando `POST /interno/sincronizar`).

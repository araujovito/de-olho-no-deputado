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

- **Uma instância EC2** (`t3.small` por padrão) rodando o `compose.aws.yaml`. PostgreSQL e
  Redis em container na própria instância: para este volume (dezenas de milhares de
  linhas, leitura cacheada) RDS e ElastiCache seriam custo sem necessidade.
- **SQS**: duas filas padrão, `deolho-ingestao` (tempo de visibilidade de 600 s) e
  `deolho-ingestao-descarte`.
- **S3**: um bucket privado, com bloqueio de acesso público ligado.
- **Papel da instância** com permissão só para essas duas filas e esse bucket.
- **CloudFront** na frente, para HTTPS e cache das páginas.

Volume do SQS: perto de 2.700 mensagens na carga inicial e cerca de 230 por dia depois.

## Antes de criar qualquer coisa

1. O alerta de cobrança (AWS Budgets, US$ 5 por padrão) faz parte do Terraform e avisa
   por e-mail a 80% do limite. Ele avisa, não bloqueia gasto.
2. Conferir na página de preços o que a conta tem de gratuito hoje. As regras do nível
   gratuito mudam e dependem da data de criação da conta; os valores citados no roteiro
   precisam ser verificados na conta real.
3. Backup: `pg_dump` diário para o mesmo bucket. Em último caso o banco é reconstruível,
   porque tudo vem de fonte pública.

## Passos

A infraestrutura está descrita em [`infra/main.tf`](../infra/main.tf) (Terraform). Ela foi
conferida com `terraform validate`, que checa a sintaxe e as referências, mas nunca foi
aplicada: o primeiro `apply` é também o primeiro teste de verdade.

Com uma conta AWS e credenciais configuradas (`aws configure`):

```sh
cd infra
terraform init
terraform apply -var email_do_alerta=voce@exemplo.com
```

O `apply` cria, nesta ordem de importância: o alerta de cobrança, as duas filas, o
bucket privado, os segredos (gerados na hora, guardados no Parameter Store), o papel da
instância, a instância e o CloudFront. No fim imprime o endereço público.

A instância se configura sozinha na primeira subida ([`infra/subida.sh.tftpl`](../infra/subida.sh.tftpl)):
instala o Docker, baixa este repositório, escreve o `.env` e roda
`docker compose -f compose.aws.yaml up -d --build`. O build acontece na própria
instância e leva alguns minutos; depois vem a carga inicial, de cerca de 40 minutos.
O andamento aparece em `/api/sincronizacoes` e na página "Como funciona".

Para desfazer tudo: `terraform destroy`.

### O que conferir depois do primeiro apply

- A porta 80 da instância aceita só o CloudFront (lista de prefixos gerenciada pela AWS).
  Não há porta 22: a manutenção é pelo Session Manager.
- A API não tem porta publicada; só a frente fala com ela, pela rede interna do Docker.
- O estado do Terraform (`terraform.tfstate`) contém os segredos gerados. Ele fica só na
  máquina de quem aplicou e está no `.gitignore`.

## O que falta decidir

- Domínio próprio ou o endereço do CloudFront.
- Se o job diário fica no agendador interno ou passa a ser acionado de fora
  (EventBridge Scheduler chamando `POST /interno/sincronizar`).

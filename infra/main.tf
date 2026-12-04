# Infraestrutura de producao na AWS.
#
# SITUACAO: escrita e validada com "terraform validate", mas NUNCA aplicada. Nenhum
# recurso existe em conta alguma. Antes do primeiro "apply", leia docs/deploy-aws.md.
#
# O desenho e o de menor custo que mantem as pecas do projeto: uma instancia EC2 rodando
# o compose.aws.yaml (frente, API, PostgreSQL e Redis), SQS e S3 reais, e CloudFront na
# frente para HTTPS.

terraform {
  required_version = ">= 1.6"
  required_providers {
    aws    = { source = "hashicorp/aws", version = "~> 5.0" }
    random = { source = "hashicorp/random", version = "~> 3.0" }
  }
}

provider "aws" {
  region = var.regiao
  default_tags {
    tags = { Projeto = "de-olho-no-deputado" }
  }
}

# O orcamento (AWS Budgets) so existe em us-east-1.
provider "aws" {
  alias  = "cobranca"
  region = "us-east-1"
}

variable "regiao" {
  description = "Regiao da AWS. Em uma conta do tipo 'projeto' a regiao e fixa e tudo precisa ser criado nela."
  type        = string
  default     = "us-east-2"
}

variable "tipo_da_instancia" {
  description = "Precisa de cerca de 2 GB de memoria para JVM, Next.js, PostgreSQL e Redis juntos."
  type        = string
  default     = "t3.small"
}

variable "email_do_alerta" {
  description = "E-mail que recebe o aviso quando o gasto do mes passar do limite. Vazio = sem alerta (uso em conta do plano gratuito, que nao gera cobranca)."
  type        = string
  default     = ""
}

variable "limite_mensal_usd" {
  description = "Valor, em dolares, a partir do qual o alerta de cobranca dispara."
  type        = number
  default     = 5
}

variable "repositorio" {
  type    = string
  default = "https://github.com/araujovito/de-olho-no-deputado.git"
}

data "aws_caller_identity" "atual" {}

data "aws_ssm_parameter" "imagem" {
  # Amazon Linux 2023 mais recente, mantida pela propria AWS.
  name = "/aws/service/ami-amazon-linux-latest/al2023-ami-kernel-default-x86_64"
}

# ---------- Alerta de cobranca: o primeiro recurso, de proposito ----------

resource "aws_budgets_budget" "mensal" {
  count        = var.email_do_alerta == "" ? 0 : 1
  provider     = aws.cobranca
  name         = "de-olho-no-deputado-mensal"
  budget_type  = "COST"
  limit_amount = tostring(var.limite_mensal_usd)
  limit_unit   = "USD"
  time_unit    = "MONTHLY"

  notification {
    comparison_operator        = "GREATER_THAN"
    threshold                  = 80
    threshold_type             = "PERCENTAGE"
    notification_type          = "ACTUAL"
    subscriber_email_addresses = [var.email_do_alerta]
  }
}

# ---------- Fila e arquivos crus ----------

resource "aws_sqs_queue" "descarte" {
  name                      = "deolho-ingestao-descarte"
  message_retention_seconds = 1209600 # 14 dias para alguem olhar o que falhou
}

resource "aws_sqs_queue" "ingestao" {
  name = "deolho-ingestao"
  # Igual ao valor usado no ambiente local (FilaIngestao.VISIBILIDADE_SEGUNDOS).
  visibility_timeout_seconds = 600
  sqs_managed_sse_enabled    = true
}

resource "aws_s3_bucket" "arquivos_crus" {
  # Nome de bucket e global na AWS; o numero da conta evita colisao.
  bucket = "deolho-arquivos-crus-${data.aws_caller_identity.atual.account_id}"
}

resource "aws_s3_bucket_public_access_block" "arquivos_crus" {
  bucket                  = aws_s3_bucket.arquivos_crus.id
  block_public_acls       = true
  block_public_policy     = true
  ignore_public_acls      = true
  restrict_public_buckets = true
}

resource "aws_s3_bucket_server_side_encryption_configuration" "arquivos_crus" {
  bucket = aws_s3_bucket.arquivos_crus.id
  rule {
    apply_server_side_encryption_by_default { sse_algorithm = "AES256" }
  }
}

# ---------- Segredos ----------

resource "random_password" "token_interno" {
  length  = 40
  special = false
}

resource "random_password" "sal_cpf" {
  length  = 40
  special = false
}

resource "random_password" "senha_do_banco" {
  length  = 32
  special = false
}

resource "aws_ssm_parameter" "segredo" {
  for_each = {
    token-interno  = random_password.token_interno.result
    sal-cpf        = random_password.sal_cpf.result
    senha-do-banco = random_password.senha_do_banco.result
  }
  name  = "/deolho/${each.key}"
  type  = "SecureString"
  value = each.value
}

# ---------- Permissoes da instancia: so o que a aplicacao usa ----------

resource "aws_iam_role" "instancia" {
  name = "deolho-instancia"
  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect    = "Allow"
      Principal = { Service = "ec2.amazonaws.com" }
      Action    = "sts:AssumeRole"
    }]
  })
}

resource "aws_iam_role_policy" "aplicacao" {
  name = "deolho-aplicacao"
  role = aws_iam_role.instancia.id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Effect   = "Allow"
        Action   = ["sqs:SendMessage", "sqs:ReceiveMessage", "sqs:DeleteMessage", "sqs:GetQueueUrl", "sqs:GetQueueAttributes"]
        Resource = [aws_sqs_queue.ingestao.arn, aws_sqs_queue.descarte.arn]
      },
      {
        Effect   = "Allow"
        Action   = ["s3:PutObject", "s3:GetObject"]
        Resource = "${aws_s3_bucket.arquivos_crus.arn}/*"
      },
      {
        Effect   = "Allow"
        Action   = ["ssm:GetParameter"]
        Resource = [for p in aws_ssm_parameter.segredo : p.arn]
      }
    ]
  })
}

# Acesso de manutencao pelo Session Manager: sem chave SSH e sem porta 22 aberta.
resource "aws_iam_role_policy_attachment" "sessao" {
  role       = aws_iam_role.instancia.name
  policy_arn = "arn:aws:iam::aws:policy/AmazonSSMManagedInstanceCore"
}

resource "aws_iam_instance_profile" "instancia" {
  name = "deolho-instancia"
  role = aws_iam_role.instancia.name
}

# ---------- Rede e instancia ----------

data "aws_ec2_managed_prefix_list" "cloudfront" {
  name = "com.amazonaws.global.cloudfront.origin-facing"
}

resource "aws_security_group" "site" {
  name        = "deolho-site"
  description = "Entrada so do CloudFront, na porta 80"

  ingress {
    description     = "HTTP vindo do CloudFront"
    from_port       = 80
    to_port         = 80
    protocol        = "tcp"
    prefix_list_ids = [data.aws_ec2_managed_prefix_list.cloudfront.id]
  }

  egress {
    description = "Saida livre: API da Camara, GitHub, imagens Docker"
    from_port   = 0
    to_port     = 0
    protocol    = "-1"
    cidr_blocks = ["0.0.0.0/0"]
  }
}

resource "aws_instance" "site" {
  ami                    = data.aws_ssm_parameter.imagem.value
  instance_type          = var.tipo_da_instancia
  iam_instance_profile   = aws_iam_instance_profile.instancia.name
  vpc_security_group_ids = [aws_security_group.site.id]

  metadata_options {
    http_tokens = "required" # IMDSv2
    # A aplicacao roda em container: a resposta do servico de metadados atravessa a
    # ponte do Docker, que conta como um salto a mais. Com o padrao (1), a API nao
    # conseguiria as credenciais do papel da instancia.
    http_put_response_hop_limit = 2
  }

  root_block_device {
    volume_size = 20
    volume_type = "gp3"
    encrypted   = true
  }

  user_data = templatefile("${path.module}/subida.sh.tftpl", {
    regiao        = var.regiao
    repositorio   = var.repositorio
    fila          = aws_sqs_queue.ingestao.name
    fila_descarte = aws_sqs_queue.descarte.name
    bucket        = aws_s3_bucket.arquivos_crus.bucket
    site_url      = "https://${aws_cloudfront_distribution.site.domain_name}"
  })
  user_data_replace_on_change = true

  # O script de subida le os segredos logo no primeiro minuto de vida da instancia.
  depends_on = [aws_iam_role_policy.aplicacao, aws_ssm_parameter.segredo]

  tags = { Name = "de-olho-no-deputado" }
}

resource "aws_eip" "site" {
  domain = "vpc"
}

resource "aws_eip_association" "site" {
  instance_id   = aws_instance.site.id
  allocation_id = aws_eip.site.id
}

# ---------- CloudFront: HTTPS e cache das paginas ----------

# Politicas gerenciadas pela AWS, buscadas pelo nome para nao fixar identificadores no codigo.
data "aws_cloudfront_cache_policy" "respeita_a_origem" {
  name = "UseOriginCacheControlHeaders-QueryStrings"
}

data "aws_cloudfront_origin_request_policy" "repassa_tudo" {
  name = "Managed-AllViewer"
}

resource "aws_cloudfront_distribution" "site" {
  enabled         = true
  comment         = "De Olho no Deputado"
  is_ipv6_enabled = true
  price_class     = "PriceClass_All"

  origin {
    origin_id   = "instancia"
    domain_name = aws_eip.site.public_dns
    custom_origin_config {
      http_port              = 80
      https_port             = 443
      origin_protocol_policy = "http-only"
      origin_ssl_protocols   = ["TLSv1.2"]
    }
  }

  default_cache_behavior {
    target_origin_id       = "instancia"
    viewer_protocol_policy = "redirect-to-https"
    allowed_methods        = ["GET", "HEAD", "OPTIONS"]
    cached_methods         = ["GET", "HEAD"]
    compress               = true
    # "CachingOptimized" seria errado aqui, porque as paginas dependem da query string
    # (periodo, filtros). Esta politica respeita os cabecalhos de cache que o Next envia.
    cache_policy_id          = data.aws_cloudfront_cache_policy.respeita_a_origem.id
    origin_request_policy_id = data.aws_cloudfront_origin_request_policy.repassa_tudo.id
  }

  restrictions {
    geo_restriction { restriction_type = "none" }
  }

  viewer_certificate {
    cloudfront_default_certificate = true
  }
}

output "endereco_publico" {
  description = "Endereco do site. A primeira carga de dados leva cerca de 40 minutos."
  value       = "https://${aws_cloudfront_distribution.site.domain_name}"
}

output "instancia" {
  description = "Para entrar: aws ssm start-session --target <este id>"
  value       = aws_instance.site.id
}

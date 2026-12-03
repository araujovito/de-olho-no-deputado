# Conciliação: por que o total não é a soma do campo da API

Medições feitas em 3 de dezembro de 2026, com os 57 deputados do RJ da 57ª legislatura.
Para repetir: `ferramentas/conciliar.py 2024`, com o ambiente local no ar.

## O problema

A primeira versão somava o campo `valorLiquido` de cada despesa devolvida pela API de
Dados Abertos. Para o deputado de id 73701, em junho de 2026:

| Origem | Valor |
|---|---|
| Soma de `valorLiquido` na API (31 registros) | R$ -10.427,56 |
| Total exibido no perfil do deputado no site da Câmara | R$ 18.836,98 |

Um total negativo não faz sentido, e publicar um ranking sobre ele seria ordenar deputados
por um defeito da fonte. O ranking ficou bloqueado até a causa aparecer.

## A causa

Olhando registro por registro, a API devolve dois grupos com convenções de sinal diferentes:

| Grupo | `valorDocumento` | `valorLiquido` na API |
|---|---|---|
| Reembolsos (combustível, escritório, telefonia, divulgação...) | positivo | **negativo** |
| Passagens emitidas pelo sistema da Câmara (SIGEPA, RPA): compra | positivo | positivo |
| Passagens: crédito de bilhete cancelado ou remarcado | negativo | negativo |

No mês do exemplo, os 27 reembolsos somavam R$ 14.632,27 e vieram todos negativos; as 4
passagens somavam R$ 4.204,71 e vieram positivas. `-14.632,27 + 4.204,71 = -10.427,56`.
Com os reembolsos positivos: `14.632,27 + 4.204,71 = 18.836,98`, o número do site.

Nos 76.053 lançamentos carregados, 51.469 não são passagem aérea. Desses, 51.155 vêm
com `valorDocumento` positivo e `valorLiquido` negativo ou zero. Os 314 restantes são
complementação do auxílio-moradia, que vem positiva nos dois campos.

## A regra adotada

```
valor líquido usado = módulo de valorLiquido, com o sinal de valorDocumento
```

O módulo de `valorLiquido` já desconta a glosa (a parte que a Câmara não reembolsou). O
sinal de `valorDocumento` distingue gasto de crédito. O valor original da API é gravado ao
lado, em `valor_liquido_api`, e a resposta inteira fica no S3.

Código: `DespesaDaCamara.liquidoNormalizado`. Testes: `DespesaDaCamaraTest`.

## A conferência

Duas fontes oficiais independentes da API: o total do perfil no site da Câmara e o
arquivo anual da cota (`camara.leg.br/cotas/Ano-AAAA.csv.zip`).

### Contra o site da Câmara

Para o deputado de id 220616, a página do perfil lista o gasto de cada mês de 2024. Os
doze valores conferidos são iguais aos do banco, ao centavo (janeiro R$ 43.927,26,
fevereiro R$ 48.884,74, junho R$ 57.246,05, entre outros), e o total do ano também:
R$ 516.374,69. Somado ao caso de junho de 2026 acima, são 13 meses de 2 deputados
conferidos à mão contra o site. É uma amostra pequena.

### Contra o arquivo anual, em escala

Cada par deputado-mês de 2024 (ano fechado, 568 pares, 19.392 lançamentos):

| Comparação com o arquivo anual | Pares iguais ao centavo |
|---|---|
| Soma de `valorLiquido` da API, sem correção | 5 de 568 |
| Banco, com a regra do sinal | 461 de 568 |
| Banco, deixando o auxílio-moradia de fora dos dois lados | 529 de 568 |

Total do ano: banco R$ 20.544.165,32; arquivo R$ 20.206.561,95; API sem correção
R$ -10.686.299,36.

## O que explica o que não bate

**Complementação do auxílio-moradia (68 pares).** O arquivo anual traz esse lançamento
com `vlrLiquido` negativo; a API traz positivo. O site da Câmara o soma como gasto: é
exatamente a diferença nos doze meses do deputado 220616, em que o banco bate com o site
e o arquivo fica cerca de R$ 8.297,60 abaixo por mês. O sistema segue o site.

**Centavos (39 pares).** Diferenças de R$ 0,05 a R$ 0,07 no mês, em lançamentos de
passagem. Causa não investigada.

**Janeiro de 2023.** O arquivo de 2023 inclui janeiro, que pertence à legislatura
anterior. O sistema começa em fevereiro, de propósito.

**2025 e 2026: o arquivo anual está incompleto.** O arquivo de 2025 tem 17.538 linhas
para a bancada, contra 20.867 na API, e o de 2026 não tem nenhuma passagem emitida pelo
sistema da Câmara. Por isso o arquivo anual não foi usado como fonte principal, só como
conferência, e só 2024 serve de comparação limpa.

## O que isto não garante

- A regra foi deduzida do comportamento observado. A documentação da API não descreve a
  convenção de sinal. Se a Câmara corrigir a API, a regra continua certa (ela não depende
  do sinal de `valorLiquido`), mas `valor_liquido_api` passará a vir igual ao valor usado.
- A conferência direta contra o site cobre 2 deputados. Para os outros, a evidência é a
  comparação com o arquivo anual.
- Restituições feitas pelo deputado depois do reembolso (`vlrRestituicao` no arquivo
  anual) não aparecem na API de despesas e não entram no total.

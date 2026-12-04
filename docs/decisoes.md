# Decisões de projeto

O que foi escolhido, o que ficou de fora e por quê. Onde o resultado difere do
roteiro original do projeto, a diferença está marcada.

## 1. O total gasto não é a soma direta do campo da API

A API devolve `valorLiquido` com sinal negativo nos reembolsos. Somado como vem, o mês de
um deputado dá um número sem relação com o que a Câmara mostra no próprio site. O sistema
usa o sinal de `valorDocumento` e o módulo de `valorLiquido`, e guarda o valor original
ao lado (`valor_liquido_api`). A investigação, os números e os limites da regra estão em
[conciliacao.md](conciliacao.md).

Esta foi a decisão que destravou o ranking: sem ela, ordenar deputados por gasto seria
ordenar por um artefato da API.

## 2. Troca do mês inteiro em vez de upsert por despesa (difere do roteiro)

O roteiro previa "upsert por id da despesa". A API não tem um id único por lançamento:
parcelas e estornos de um mesmo bilhete repetem `codDocumento`, e um lançamento pode
desaparecer de uma leitura para outra (glosa total, correção).

Cada mês de cada deputado é um "recorte", trocado inteiro em uma transação:

- o conteúdo é ordenado de forma canônica e recebe um hash SHA-256;
- hash igual ao gravado: nada é escrito, nenhum cache é invalidado;
- hash diferente: o mês é apagado e regravado, e só o cache daquele deputado cai.

Rodar duas vezes dá o mesmo banco, que é a propriedade que o upsert buscava. O teste
`IngestaoIT.rodarDeNovoNaoDuplicaNemRegrava` cobre isso.

## 3. 46 cadeiras, 57 pessoas

A bancada do RJ tem 46 cadeiras, mas 57 pessoas exerceram o mandato em algum momento da
legislatura (suplentes que assumiram, titulares que se licenciaram). O sistema importa
todas e marca quem está em exercício. Deixar os outros 11 de fora apagaria gasto real do
período; misturar sem marca faria a bancada parecer maior do que é.

Os períodos de exercício de cada um são reconstruídos do histórico da Câmara
(`PeriodosDeMandato`). Eles servem para duas coisas: decidir quem entra na lista de um
mês e medir a participação em votações só contra as votações que aconteceram enquanto a
pessoa era deputada.

## 4. CPF de fornecedor nunca é gravado inteiro

A Câmara publica o CPF de fornecedores pessoa física (locadores de imóvel, por exemplo).
O dado é público, mas é dado pessoal, e este projeto não precisa dele inteiro para nada.

- CNPJ: gravado completo. É dado de empresa e é o que permite somar por fornecedor.
- CPF: gravado mascarado (`***.456.789-**`, o formato do Portal da Transparência). Para
  agrupar as notas do mesmo fornecedor usa-se um hash com segredo (`DEOLHO_INGESTAO_SAL_CPF`).
  O segredo existe porque um CPF tem só 11 dígitos: sem ele, o hash seria revertido por
  força bruta em minutos.

O CPF completo continua existindo no arquivo cru guardado no S3, que é cópia fiel da
resposta da Câmara e não é público.

## 5. Fornecedor é uma view, não uma tabela (difere do roteiro)

O roteiro previa uma tabela `Fornecedor` com `total_recebido` e `quantidade_notas`. Total
guardado em tabela precisa ser recalculado a cada importação e pode sair de sincronia. A
view `fornecedor` calcula na hora a partir das despesas e não tem como divergir.

## 6. Votações vêm dos arquivos anuais, não da API (difere do roteiro)

O Plenário tem perto de 1.800 votações por ano e cerca de 150 são nominais (as únicas em
que o voto de cada deputado fica registrado). Pela API seria preciso consultar os votos
de cada uma para descobrir quais são. O arquivo anual de votos da própria Câmara já traz
exatamente as nominais. O mesmo vale para os projetos apresentados.

Só o tema de cada projeto votado é buscado na API, uma vez por projeto.

## 7. "Português simples" sem reescrever o projeto (difere do roteiro)

O roteiro pedia, para cada votação, "o que foi votado e o que muda na vida das pessoas".
A primeira parte está feita. Da segunda, existe uma versão reduzida: uma frase em palavras
simples sobre o que o projeto propõe, sem dizer o que ele muda na vida de ninguém.

- **O que estava sendo decidido** é classificado a partir do texto oficial (`TipoVotacao`):
  texto principal, pedido de urgência, destaque, emenda, requerimento, redação final. Cada
  tipo tem uma explicação fixa, escrita uma vez e revisável. Isso importa porque a maioria
  das votações nominais não é "o projeto": mostrar "votou Sim no PL X" para um
  requerimento de adiamento passaria uma ideia errada.
- **De que trata o projeto** é a ementa oficial, rotulada como "resumo oficial".
- **A frase em palavras simples** (`resumoSimples` na API) reescreve só o que a ementa
  diz. Ela fica em `backend/src/main/resources/resumos-simples.tsv`, com as regras de
  escrita no cabeçalho: nada que não esteja na ementa, nenhum adjetivo de valor, e nenhuma
  frase quando a ementa não diz o que o projeto faz ("Altera a Lei nº X"). Fica em tabela
  própria (`resumo_simples`), separada do dado da Câmara, e é recarregada do arquivo a
  cada subida. Hoje cobre 33 dos 200 projetos com votação de texto principal, os de 2026.
  As frases foram redigidas com apoio de modelo de linguagem e ainda não passaram por
  revisão de uma segunda pessoa; o arquivo existe para que cada uma possa ser contestada.
  A API já devolve o campo; a tela ainda não o mostra.
- **O que muda na vida das pessoas**, no sentido de efeito prático, continua de fora:
  exigiria interpretar cada projeto além do que o texto oficial afirma.

Por padrão as telas mostram só as votações do texto principal; as demais ficam a um
filtro de distância.

## 8. Participação em votações, não "presença"

A API não entrega a presença em sessões de forma confiável para um número simples. O que
o sistema mede é verificável: em quantas votações nominais do Plenário o deputado
registrou voto, das que ocorreram durante o mandato dele. O limite está dito na tela:
ausência justificada (missão oficial, licença médica) aparece igual a qualquer outra.

## 9. Neutralidade como regra de código

- Paleta sem vermelho nem azul. "Sim" é verde e "Não" é cinza-escuro, para "Não" não
  parecer "errado". Todo voto tem símbolo e palavra, não só cor.
- Listas ordenam por valor, nome ou data, e o critério aparece escrito.
- O aviso "acima da média" tem definição fixa (mais de 1,5 vez a média do período), usa a
  frase do roteiro e sempre aponta para o documento original.
- O limite da cota aparece ao lado de cada total. Passar do limite em um mês é possível
  dentro da regra (saldo acumulado no ano), e a tela diz isso.

## 10. Fila, arquivo cru e cache

- **SQS**: o agendador enfileira cerca de 2.700 tarefas pequenas ("busque o mês M do
  deputado D") e termina. Um trabalhador consome uma por vez, porque o gargalo é a API da
  Câmara. A mensagem diz o que buscar e não carrega dados, então repetir uma tarefa é
  seguro. Falhou cinco vezes: vai para a fila de descarte e a execução registra o erro.
- **S3**: cada resposta de despesas é guardada como chegou, com o hash na chave. Serve
  para auditar um número e para reprocessar depois de mudar uma regra, sem depender da API.
- **Redis**: ranking e perfil mudam no máximo uma vez por dia. Se o Redis cair, a
  consulta vai ao PostgreSQL; o cache nunca é ponto de falha.
- **Releitura diária dos últimos 4 meses** (o roteiro previa 2): as notas chegam com
  atraso e as glosas alteram valores depois.

## 11. O que não foi feito

| Item do roteiro | Situação |
|---|---|
| Publicação na AWS com URL pública | Não feita: depende de uma conta AWS. A infraestrutura está pronta em `infra/` (Terraform validado, nunca aplicado) e o passo a passo em [deploy-aws.md](deploy-aws.md). Localmente, SQS e S3 rodam no LocalStack com o mesmo código. |
| Lambda para o job diário | O job é do Spring Scheduler. Para acionar de fora há `POST /interno/sincronizar`, protegido por token. |
| "O que muda na vida das pessoas" em cada votação | Parcial: frase simples baseada na ementa para 33 projetos (item 7); efeito prático fica fora. |
| Alertas por e-mail ou WhatsApp, resumo semanal | Previstos para a V2 no roteiro. O "seguir" atual é local ao navegador, sem cadastro. |
| Brasil inteiro e Senado | Previstos para V2 e V3. A UF é configuração (`deolho.uf`), não está espalhada no código. |
| Post no LinkedIn e currículo | São do autor. |

import type { Metadata } from "next";
import { Cartao, Titulo } from "@/componentes/Estrutura";
import { api } from "@/lib/api";
import { data, dataEHora, mesEAno, numero, reais } from "@/lib/formato";

export const metadata: Metadata = {
  title: "Como funciona, fontes e limites",
  description: "De onde vêm os dados do De Olho no Deputado, como os números são calculados e o que eles não dizem.",
};

// Renderizada a cada visita: mostra a situacao dos dados "agora", e nao pode depender de a
// API estar no ar na hora de construir a imagem Docker.
export const dynamic = "force-dynamic";

function Link({ href, children }: { href: string; children: React.ReactNode }) {
  return (
    <a href={href} target="_blank" rel="noopener noreferrer" className="text-verde underline">
      {children} ↗
    </a>
  );
}

export default async function ComoFunciona() {
  const [meta, sincronizacoes] = await Promise.all([api.meta(), api.sincronizacoes()]);

  return (
    <div className="space-y-4">
      <h1 className="text-2xl font-bold leading-tight sm:text-3xl">Como funciona, fontes e limites</h1>
      <p className="text-suave">
        O De Olho no Deputado mostra dados públicos da Câmara dos Deputados sobre os deputados federais do Rio de Janeiro, em
        linguagem simples. É um projeto independente, sem ligação com a Câmara, com partidos ou com candidatos.
      </p>

      <Cartao>
        <Titulo>O que você precisa saber antes de ler um número</Titulo>
        <ul className="list-disc space-y-2 pl-5">
          <li>
            <strong>Gasto alto não é irregularidade.</strong> A cota existe para ser usada no mandato. Quem viaja mais ao estado ou
            mantém escritório maior gasta mais, dentro da regra.
          </li>
          <li>
            <strong>Não há ranking de &quot;bom&quot; ou &quot;ruim&quot;.</strong> As listas são ordenadas por valor, por nome ou por data, e o
            critério aparece sempre escrito.
          </li>
          <li>
            <strong>Todo número tem link para a fonte oficial</strong> e a data da última conferência com a Câmara.
          </li>
          <li>
            <strong>Não afirmamos nada sobre a intenção de ninguém.</strong> Quando um gasto fica acima da média, dizemos só isso, e
            apontamos o documento original.
          </li>
        </ul>
      </Cartao>

      <Cartao>
        <Titulo>O que é a cota parlamentar</Titulo>
        <p>
          É o dinheiro público que reembolsa despesas do mandato: passagens, combustível, aluguel e manutenção de escritório,
          divulgação do mandato, hospedagem, alimentação, telefonia, segurança, entre outras. O nome oficial é Cota para o
          Exercício da Atividade Parlamentar (CEAP).
        </p>
        <p className="numeros mt-2">
          O limite mensal muda de estado para estado, porque considera o preço das passagens até Brasília. Para o Rio de Janeiro
          é de <strong>{meta.limiteMensal ? reais(meta.limiteMensal) : "valor não disponível"}</strong> por deputado (valor
          conferido em {data(meta.limiteConferidoEm)} na <Link href={meta.limiteFonte}>página da Câmara sobre a cota</Link>).
        </p>
        <p className="mt-2">
          O que sobra em um mês pode ser usado nos meses seguintes do mesmo ano, mas não passa para o ano seguinte. Por isso um
          deputado pode ficar acima do limite em um mês sem ter ultrapassado a cota.
        </p>
      </Cartao>

      <Cartao>
        <Titulo>De onde vêm os dados</Titulo>
        <ul className="list-disc space-y-2 pl-5">
          <li>
            <strong>Deputados e despesas:</strong> <Link href="https://dadosabertos.camara.leg.br/swagger/api.html">API de Dados Abertos da Câmara</Link>,
            consultada todo dia de madrugada.
          </li>
          <li>
            <strong>Votações, votos e projetos:</strong> <Link href="https://dadosabertos.camara.leg.br/swagger/api.html#staticfile">arquivos anuais da Câmara</Link>,
            também lidos todo dia.
          </li>
          <li>
            <strong>Limite da cota:</strong> <Link href={meta.limiteFonte}>página oficial da cota parlamentar</Link>. A Câmara não
            publica esse valor em formato de dados, então ele é copiado à mão e traz a data em que foi conferido.
          </li>
        </ul>
        <p className="mt-3 text-sm text-suave">
          Guardamos uma cópia de cada resposta da Câmara exatamente como chegou. Se um número for questionado, dá para mostrar de
          onde saiu.
        </p>
      </Cartao>

      <Cartao>
        <Titulo>Como os números são calculados</Titulo>
        <dl className="space-y-3">
          <div>
            <dt className="font-semibold">Total gasto</dt>
            <dd>
              Soma do valor líquido de cada lançamento: o valor da nota menos a parte que a Câmara não reembolsou (a
              &quot;glosa&quot;). Créditos de passagem cancelada ou remarcada entram com valor negativo e diminuem o total.
            </dd>
          </div>
          <div>
            <dt className="font-semibold">Uma correção que fazemos</dt>
            <dd>
              A API da Câmara devolve o valor líquido dos reembolsos com o sinal trocado (negativo), embora o valor da nota venha
              positivo. Somar o campo como vem dá um total que não bate com o site da própria Câmara. Usamos o sinal do valor da
              nota. O valor original fica guardado junto, para conferência.
            </dd>
          </div>
          <div>
            <dt className="font-semibold">Mês do gasto</dt>
            <dd>
              É o mês a que a Câmara atribui a despesa, que pode ser diferente da data impressa na nota.
            </dd>
          </div>
          <div>
            <dt className="font-semibold">Quem aparece na lista de um período</dt>
            <dd>
              Quem estava no exercício do mandato em algum dia do período, ou tem despesa lançada nele. Suplentes que assumiram e
              titulares licenciados aparecem identificados, nunca misturados em um só mandato.
            </dd>
          </div>
          <div>
            <dt className="font-semibold">&quot;Acima da média da bancada&quot;</dt>
            <dd>
              Aparece quando o gasto passa de uma vez e meia a média dos deputados listados no mesmo período. É um corte
              escolhido por nós, só para indicar onde vale abrir os documentos.
            </dd>
          </div>
          <div>
            <dt className="font-semibold">Participação em votações</dt>
            <dd>
              Em quantas votações nominais do Plenário o deputado registrou voto, entre as que aconteceram enquanto ele estava no
              mandato. Votações simbólicas (sem registro individual) e de comissões não entram.
            </dd>
          </div>
          <div>
            <dt className="font-semibold">Assunto das votações</dt>
            <dd>É a classificação oficial que a Câmara dá ao projeto. Não classificamos por conta própria.</dd>
          </div>
        </dl>
      </Cartao>

      <Cartao>
        <Titulo>O que estes dados não mostram</Titulo>
        <ul className="list-disc space-y-2 pl-5">
          <li>
            Salário, verba de gabinete (assessores) e imóvel funcional: não fazem parte da cota. Do auxílio-moradia, só aparece a
            parte que o deputado completa com a cota.
          </li>
          <li>
            O motivo de uma ausência em votação. Missão oficial e licença médica contam como &quot;sem voto registrado&quot;, igual a uma
            falta sem justificativa.
          </li>
          <li>
            O que um projeto muda na prática. Mostramos o resumo oficial (a &quot;ementa&quot;) e o que estava sendo decidido naquela
            votação. Não reescrevemos o conteúdo, para não trocar o texto pela nossa leitura dele.
          </li>
          <li>
            Os meses mais recentes por inteiro: as notas chegam à Câmara com atraso e ainda passam por conferência. Por isso
            relemos os últimos meses todos os dias.
          </li>
          <li>O CPF de fornecedores pessoa física aparece mascarado. CNPJ de empresa aparece completo.</li>
          <li>Só a legislatura atual (desde fevereiro de 2023) e só deputados federais do Rio de Janeiro.</li>
        </ul>
      </Cartao>

      <Cartao>
        <Titulo>Situação dos dados agora</Titulo>
        <p className="numeros">
          {numero(meta.deputados)} deputados ({numero(meta.emExercicio)} em exercício), {numero(meta.notas)} lançamentos de despesa
          e {numero(meta.votacoes)} votações nominais, de {mesEAno(meta.primeiroMes.mes, meta.primeiroMes.ano)} a{" "}
          {mesEAno(meta.ultimoMes.mes, meta.ultimoMes.ano)}.
        </p>
        <h3 className="mb-1 mt-3 text-sm font-bold">Últimas atualizações</h3>
        {sincronizacoes.length === 0 ? (
          <p className="text-suave">Ainda não houve atualização.</p>
        ) : (
          <ul className="numeros divide-y divide-linha text-sm">
            {sincronizacoes.map((s) => (
              <li key={s.id} className="py-2">
                <span className="font-medium">{dataEHora(s.iniciadaEm)}</span> ·{" "}
                {s.concluidaEm ? "concluída" : `em andamento (${numero(s.tarefasFeitas)} de ${numero(s.tarefasTotal)} consultas)`} ·{" "}
                {numero(s.registrosNovos)} registros novos, {numero(s.registrosAlterados)} alterados
                {s.erros > 0 ? `, ${numero(s.erros)} consultas com erro` : ""}
              </li>
            ))}
          </ul>
        )}
      </Cartao>

      <Cartao>
        <Titulo>Achou um erro?</Titulo>
        <p>
          O código e as regras de cálculo são abertos. Se um número não bater com a fonte oficial, o erro é nosso e queremos
          corrigir: abra um aviso no <Link href="https://github.com/araujovito/de-olho-no-deputado/issues">repositório do projeto</Link>.
        </p>
        <p className="mt-2 text-sm text-suave">
          Inspirado no trabalho do <Link href="https://siga-o-gasto.com.br">Siga o Gasto</Link>, que organiza os documentos da
          cota de todo o país para quem faz análise.
        </p>
      </Cartao>
    </div>
  );
}

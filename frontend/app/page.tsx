import Link from "next/link";
import { BarraDoLimite } from "@/componentes/Barras";
import { Aviso, Fontes, Foto, situacaoDoMandato } from "@/componentes/Estrutura";
import { api } from "@/lib/api";
import { dataEHora, numero, reais, textoDe } from "@/lib/formato";
import { chaveDoPeriodo, lerPeriodo, nomeDoPeriodo, opcoesDePeriodo } from "@/lib/periodo";

type Props = { searchParams: Promise<Record<string, string | string[] | undefined>> };

const ORDENS = [
  { valor: "maior", rotulo: "Maior gasto primeiro" },
  { valor: "menor", rotulo: "Menor gasto primeiro" },
  { valor: "nome", rotulo: "Ordem alfabética" },
];

const semAcento = (texto: string) => texto.normalize("NFD").replace(/\p{M}/gu, "").toLowerCase();

export default async function Inicio({ searchParams }: Props) {
  const consulta = await searchParams;
  const meta = await api.meta();
  const periodo = lerPeriodo(textoDe(consulta.periodo), meta);
  const categoria = meta.categorias.find((c) => c === textoDe(consulta.categoria)) ?? null;
  const ordem = ORDENS.find((o) => o.valor === textoDe(consulta.ordem))?.valor ?? "maior";
  const busca = textoDe(consulta.busca) ?? "";

  const ranking = await api.ranking({ ano: periodo.ano, mes: periodo.mes, categoria, ordem });
  const termo = semAcento(busca);
  const itens = termo
    ? ranking.itens.filter((l) => semAcento(l.deputado.nome).includes(termo) || semAcento(l.deputado.partido ?? "") === termo)
    : ranking.itens;
  const chave = chaveDoPeriodo(periodo);
  const campo = "mt-1 w-full rounded-lg border border-linha bg-white px-3 py-2.5 text-base";

  return (
    <>
      <section>
        <p className="text-sm font-semibold uppercase tracking-wide text-verde">Cota parlamentar · {meta.uf}</p>
        <h1 className="mt-1 text-2xl font-bold leading-tight sm:text-3xl">
          Quanto os deputados federais do Rio gastaram em {nomeDoPeriodo(periodo)}?
        </h1>
        <p className="numeros mt-4 text-4xl font-extrabold tracking-tight text-verde sm:text-5xl">{reais(ranking.totalDaBancada)}</p>
        <p className="numeros mt-2 text-suave">
          {categoria ? `Só em "${categoria}". ` : ""}
          Soma de {numero(ranking.itens.length)} deputados. Média de {reais(ranking.media)} por deputado.
          {ranking.limite && ` ${ranking.limiteDescricao}, por deputado: ${reais(ranking.limite)}.`}
        </p>
        <p className="mt-2 text-sm text-suave">
          A cota parlamentar é o dinheiro público que reembolsa despesas do mandato: passagens, combustível, escritório,
          divulgação, entre outras.{" "}
          <Link href="/como-funciona" className="underline">
            Entenda
          </Link>
          .
        </p>
      </section>

      <form method="get" action="/" className="mt-6 grid grid-cols-1 gap-3 rounded-xl border border-linha bg-white p-4 sm:grid-cols-2">
        <label className="text-sm font-semibold sm:col-span-2">
          Buscar por nome ou partido
          <input type="search" name="busca" defaultValue={busca} placeholder="Ex.: Silva ou PSD" className={campo} />
        </label>
        <label className="text-sm font-semibold">
          Período
          <select name="periodo" defaultValue={chave} className={campo}>
            {opcoesDePeriodo(meta).map((grupo) => (
              <optgroup key={grupo.ano} label={String(grupo.ano)}>
                {grupo.opcoes.map((o) => (
                  <option key={o.valor} value={o.valor}>
                    {o.rotulo}
                  </option>
                ))}
              </optgroup>
            ))}
          </select>
        </label>
        <label className="text-sm font-semibold">
          Tipo de gasto
          <select name="categoria" defaultValue={categoria ?? ""} className={campo}>
            <option value="">Todos</option>
            {meta.categorias.map((c) => (
              <option key={c} value={c}>
                {c}
              </option>
            ))}
          </select>
        </label>
        <label className="text-sm font-semibold">
          Ordem
          <select name="ordem" defaultValue={ordem} className={campo}>
            {ORDENS.map((o) => (
              <option key={o.valor} value={o.valor}>
                {o.rotulo}
              </option>
            ))}
          </select>
        </label>
        <button type="submit" className="self-end rounded-lg bg-verde px-4 py-2.5 font-semibold text-white">
          Aplicar
        </button>
      </form>

      <div className="mt-4 space-y-2">
        <p className="text-sm text-suave">
          <strong className="text-tinta">Critério da lista:</strong> {ranking.criterio.toLowerCase()}. A ordem é só pelo valor;
          não é uma avaliação do mandato.
        </p>
        <Aviso>
          Os meses mais recentes ainda podem mudar: as notas chegam à Câmara com atraso e passam por conferência.
        </Aviso>
      </div>

      {itens.length === 0 ? (
        <p className="mt-6 rounded-xl border border-linha bg-white p-6 text-center text-suave">
          {busca ? `Nenhum deputado do Rio encontrado para "${busca}".` : "Ainda não há dados para este período."}
        </p>
      ) : (
        <ol className="mt-4 space-y-3">
          {itens.map((linha) => (
            <li key={linha.deputado.id}>
              <Link
                href={`/deputado/${linha.deputado.id}?periodo=${chave}`}
                className="block rounded-xl border border-linha bg-white p-4 no-underline hover:border-verde-medio"
              >
                <div className="flex items-center gap-3">
                  <span className="numeros w-7 shrink-0 text-center text-sm font-bold text-suave" aria-label={`Posição ${linha.posicao}`}>
                    {linha.posicao}º
                  </span>
                  <Foto url={linha.deputado.fotoUrl} nome={linha.deputado.nome} />
                  <div className="min-w-0 flex-1">
                    <p className="truncate font-bold">{linha.deputado.nome}</p>
                    <p className="text-sm text-suave">
                      {linha.deputado.partido ?? "sem partido"} · {situacaoDoMandato(linha.deputado)}
                    </p>
                  </div>
                </div>
                <p className="numeros mt-3 text-2xl font-extrabold">{reais(linha.total)}</p>
                <BarraDoLimite valor={linha.total} limite={ranking.limite} rotuloDoLimite={ranking.limiteDescricao ?? ""} />
                {linha.bemAcimaDaMedia && (
                  <p className="mt-2 text-sm text-aviso">
                    <span aria-hidden="true">ⓘ </span>Gasto acima da média da bancada neste período — veja os documentos originais.
                  </p>
                )}
                {!linha.noMandatoNoPeriodo && (
                  <p className="mt-2 text-sm text-suave">Não estava no exercício do mandato neste período; os lançamentos são de despesas anteriores.</p>
                )}
              </Link>
            </li>
          ))}
        </ol>
      )}

      <Fontes fontes={ranking.fontes} atualizadoEm={dataEHora(ranking.atualizadoEm)} />
    </>
  );
}

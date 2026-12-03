import type { Metadata } from "next";
import { CartaoDeVotacao } from "@/componentes/CartaoDeVotacao";
import { Aviso, Paginacao } from "@/componentes/Estrutura";
import { api } from "@/lib/api";
import { inteiroDe, numero, textoDe } from "@/lib/formato";

type Props = { searchParams: Promise<Record<string, string | string[] | undefined>> };

export const metadata: Metadata = {
  title: "Votações",
  description: "O que foi votado no Plenário da Câmara e como cada deputado do Rio de Janeiro votou.",
};

export default async function Votacoes({ searchParams }: Props) {
  const consulta = await searchParams;
  const meta = await api.meta();
  const tema = meta.temas.find((t) => t === textoDe(consulta.tema)) ?? null;
  const todas = textoDe(consulta.tipo) === "todas";
  const pagina = inteiroDe(consulta.pagina) ?? 1;
  const votacoes = await api.votacoes({ tema, tipo: todas ? null : "TEXTO_PRINCIPAL", pagina });
  const href = (p: number) => {
    const q = new URLSearchParams();
    if (tema) q.set("tema", tema);
    if (todas) q.set("tipo", "todas");
    if (p > 1) q.set("pagina", String(p));
    const texto = q.toString();
    return `/votacoes${texto ? `?${texto}` : ""}`;
  };

  return (
    <>
      <p className="text-sm font-semibold uppercase tracking-wide text-verde">Plenário da Câmara</p>
      <h1 className="mt-1 text-2xl font-bold leading-tight sm:text-3xl">O que foi votado, e como o Rio votou</h1>
      <p className="mt-2 text-suave">
        Votações em que cada deputado registra o voto. Para cada uma: de qual projeto se trata, o que estava sendo decidido e
        como votou cada deputado do Rio.
      </p>

      <form method="get" className="mt-4 flex flex-wrap items-end gap-2 rounded-xl border border-linha bg-white p-4">
        <label className="min-w-40 flex-1 text-sm font-semibold">
          Assunto
          <select name="tema" defaultValue={tema ?? ""} className="mt-1 w-full rounded-lg border border-linha bg-white px-3 py-2.5 text-base">
            <option value="">Todos</option>
            {meta.temas.map((t) => (
              <option key={t} value={t}>
                {t}
              </option>
            ))}
          </select>
        </label>
        <label className="min-w-40 flex-1 text-sm font-semibold">
          Tipo de votação
          <select name="tipo" defaultValue={todas ? "todas" : ""} className="mt-1 w-full rounded-lg border border-linha bg-white px-3 py-2.5 text-base">
            <option value="">Só o texto principal dos projetos</option>
            <option value="todas">Todas (inclui urgências, destaques e requerimentos)</option>
          </select>
        </label>
        <button type="submit" className="rounded-lg bg-verde px-4 py-2.5 font-semibold text-white">
          Aplicar
        </button>
      </form>

      <div className="mt-4">
        <Aviso>
          O resumo de cada projeto é o texto oficial da Câmara (a &quot;ementa&quot;). Não reescrevemos o conteúdo dos projetos, para
          não trocar o que eles dizem pela nossa interpretação.
        </Aviso>
      </div>

      <p className="numeros mt-4 text-sm text-suave">
        {numero(votacoes.total)} votações{tema ? ` sobre ${tema}` : ""}, da mais recente para a mais antiga.
      </p>
      <div className="mt-2 space-y-3">
        {votacoes.itens.length === 0 && (
          <p className="rounded-xl border border-linha bg-white p-6 text-center text-suave">Nenhuma votação com estes filtros.</p>
        )}
        {votacoes.itens.map((v) => (
          <CartaoDeVotacao key={v.id} votacao={v} />
        ))}
      </div>
      <Paginacao pagina={votacoes.pagina} total={votacoes.total} porPagina={votacoes.itensPorPagina} href={href} />
    </>
  );
}

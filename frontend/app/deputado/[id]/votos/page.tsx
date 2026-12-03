import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { CartaoDeVotacao } from "@/componentes/CartaoDeVotacao";
import { Paginacao } from "@/componentes/Estrutura";
import { Voto } from "@/componentes/Voto";
import { api } from "@/lib/api";
import { inteiroDe, numero, textoDe } from "@/lib/formato";

type Props = {
  params: Promise<{ id: string }>;
  searchParams: Promise<Record<string, string | string[] | undefined>>;
};

export const metadata: Metadata = { title: "Votos" };

export default async function Votos({ params, searchParams }: Props) {
  const id = inteiroDe((await params).id);
  if (!id) notFound();
  const consulta = await searchParams;
  const meta = await api.meta();
  const tema = meta.temas.find((t) => t === textoDe(consulta.tema)) ?? null;
  const todas = textoDe(consulta.tipo) === "todas";
  const pagina = inteiroDe(consulta.pagina) ?? 1;
  const perfil = await api.perfil(id, {});
  if (!perfil) notFound();
  const votos = await api.votosDoDeputado(id, { tema, tipo: todas ? null : "TEXTO_PRINCIPAL", pagina });
  const href = (p: number, t: string | null = tema, tudo = todas) => {
    const q = new URLSearchParams();
    if (t) q.set("tema", t);
    if (tudo) q.set("tipo", "todas");
    if (p > 1) q.set("pagina", String(p));
    const texto = q.toString();
    return `/deputado/${id}/votos${texto ? `?${texto}` : ""}`;
  };

  return (
    <>
      <p className="text-sm">
        <Link href={`/deputado/${id}`} className="text-verde underline">
          ← {perfil.deputado.nome}
        </Link>
      </p>
      <h1 className="mt-2 text-2xl font-bold leading-tight">Como {perfil.deputado.nome} votou</h1>
      <p className="numeros mt-1 text-suave">
        {numero(votos.total)} {todas ? "votações nominais do Plenário" : "votações do texto principal de projetos"}
        {tema ? ` sobre ${tema}` : ""}, da mais recente para a mais antiga.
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

      <div className="mt-4 space-y-3">
        {votos.itens.length === 0 && (
          <p className="rounded-xl border border-linha bg-white p-6 text-center text-suave">Nenhum voto registrado com estes filtros.</p>
        )}
        {votos.itens.map((v) => (
          <CartaoDeVotacao
            key={v.votacao.id}
            votacao={v.votacao}
            extra={
              <p className="mt-3 flex items-center gap-2 text-sm">
                <span className="font-semibold">Voto de {perfil.deputado.nome}:</span> <Voto voto={v.voto} />
              </p>
            }
          />
        ))}
      </div>
      <Paginacao pagina={votos.pagina} total={votos.total} porPagina={votos.itensPorPagina} href={(p) => href(p)} />
    </>
  );
}

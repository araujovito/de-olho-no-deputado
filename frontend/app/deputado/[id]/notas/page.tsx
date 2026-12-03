import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { Fontes, Paginacao } from "@/componentes/Estrutura";
import { api } from "@/lib/api";
import { data, inteiroDe, numero, reais, textoDe } from "@/lib/formato";
import { chaveDoPeriodo, lerPeriodo, nomeDoPeriodo } from "@/lib/periodo";

type Props = {
  params: Promise<{ id: string }>;
  searchParams: Promise<Record<string, string | string[] | undefined>>;
};

export const metadata: Metadata = { title: "Notas da cota parlamentar" };

export default async function Notas({ params, searchParams }: Props) {
  const id = inteiroDe((await params).id);
  if (!id) notFound();
  const consulta = await searchParams;
  const meta = await api.meta();
  const periodo = lerPeriodo(textoDe(consulta.periodo), meta);
  const categoria = meta.categorias.find((c) => c === textoDe(consulta.categoria)) ?? null;
  const pagina = inteiroDe(consulta.pagina) ?? 1;

  const perfil = await api.perfil(id, { ano: periodo.ano, mes: periodo.mes ?? undefined });
  if (!perfil) notFound();
  const notas = await api.notas(id, { ano: periodo.ano, mes: periodo.mes, categoria, pagina });
  const chave = chaveDoPeriodo(periodo);
  const href = (p: number, c: string | null = categoria) =>
    `/deputado/${id}/notas?periodo=${chave}${c ? `&categoria=${encodeURIComponent(c)}` : ""}${p > 1 ? `&pagina=${p}` : ""}`;
  const categorias = periodo.mes === null ? perfil.categoriasDoAno : perfil.categoriasDoMes;

  return (
    <>
      <p className="text-sm">
        <Link href={`/deputado/${id}?periodo=${chave}`} className="text-verde underline">
          ← {perfil.deputado.nome}
        </Link>
      </p>
      <h1 className="mt-2 text-2xl font-bold leading-tight">
        Notas de {perfil.deputado.nome} em {nomeDoPeriodo(periodo)}
      </h1>
      <p className="numeros mt-1 text-suave">
        {numero(notas.total)} {notas.total === 1 ? "lançamento" : "lançamentos"}
        {categoria ? ` em "${categoria}"` : ""}, do maior para o menor valor.
      </p>

      <nav aria-label="Filtrar por tipo de gasto" className="mt-4 flex flex-wrap gap-2 text-sm">
        <Link href={href(1, null)} className={`rounded-full border px-3 py-1.5 ${categoria === null ? "border-verde bg-verde text-white" : "border-linha bg-white"}`}>
          Todos
        </Link>
        {categorias.map((c) => (
          <Link
            key={c.categoria}
            href={href(1, c.categoria)}
            className={`rounded-full border px-3 py-1.5 ${categoria === c.categoria ? "border-verde bg-verde text-white" : "border-linha bg-white"}`}
          >
            {c.categoria}
          </Link>
        ))}
      </nav>

      {notas.itens.length === 0 ? (
        <p className="mt-6 rounded-xl border border-linha bg-white p-6 text-center text-suave">Nenhum lançamento neste período.</p>
      ) : (
        <ul className="mt-4 space-y-3">
          {notas.itens.map((nota) => (
            <li key={nota.id} className="rounded-xl border border-linha bg-white p-4">
              <div className="flex items-baseline justify-between gap-3">
                <span className="font-bold">{nota.fornecedor ?? "Fornecedor não informado"}</span>
                <span className="numeros whitespace-nowrap text-lg font-extrabold">{reais(nota.valorLiquido)}</span>
              </div>
              <p className="text-sm text-suave">
                {nota.categoria} · {data(nota.data)}
                {nota.fornecedorDocumento ? ` · ${nota.fornecedorDocumento}` : ""}
              </p>
              <p className="mt-1 text-xs text-suave">Classificação da Câmara: {nota.tipoDespesa}</p>
              {nota.valorLiquido < 0 && (
                <p className="mt-1 text-sm text-suave">Valor negativo é crédito: em geral, bilhete aéreo cancelado ou remarcado.</p>
              )}
              {nota.valorGlosa > 0 && (
                <p className="numeros mt-1 text-sm text-suave">
                  Nota de {reais(nota.valorDocumento)}; a Câmara não reembolsou {reais(nota.valorGlosa)} (glosa).
                </p>
              )}
              {nota.urlDocumento ? (
                <a href={nota.urlDocumento} target="_blank" rel="noopener noreferrer" className="mt-2 inline-block text-sm font-semibold text-verde underline">
                  Ver o documento original ↗
                </a>
              ) : (
                <p className="mt-2 text-sm text-suave">A Câmara não publica o documento deste tipo de lançamento.</p>
              )}
            </li>
          ))}
        </ul>
      )}

      <Paginacao pagina={notas.pagina} total={notas.total} porPagina={notas.itensPorPagina} href={(p) => href(p)} />
      <Fontes fontes={perfil.fontes} />
    </>
  );
}

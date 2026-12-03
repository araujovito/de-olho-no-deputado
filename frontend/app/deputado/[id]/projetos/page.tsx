import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { Paginacao } from "@/componentes/Estrutura";
import { api } from "@/lib/api";
import { data, inteiroDe, numero } from "@/lib/formato";

type Props = {
  params: Promise<{ id: string }>;
  searchParams: Promise<Record<string, string | string[] | undefined>>;
};

export const metadata: Metadata = { title: "Projetos apresentados" };

export default async function Projetos({ params, searchParams }: Props) {
  const id = inteiroDe((await params).id);
  if (!id) notFound();
  const pagina = inteiroDe((await searchParams).pagina) ?? 1;
  const perfil = await api.perfil(id, {});
  if (!perfil) notFound();
  const projetos = await api.proposicoesDoDeputado(id, { pagina });

  return (
    <>
      <p className="text-sm">
        <Link href={`/deputado/${id}`} className="text-verde underline">
          ← {perfil.deputado.nome}
        </Link>
      </p>
      <h1 className="mt-2 text-2xl font-bold leading-tight">Projetos de {perfil.deputado.nome}</h1>
      <p className="numeros mt-1 text-suave">
        {numero(projetos.total)} projetos de lei, propostas de emenda à Constituição e similares apresentados nesta legislatura,
        como autor ou coautor. Quantidade de projetos não mede a qualidade do mandato.
      </p>
      <ul className="mt-4 space-y-3">
        {projetos.itens.map((projeto) => (
          <li key={projeto.id} className="rounded-xl border border-linha bg-white p-4">
            <a href={projeto.url} target="_blank" rel="noopener noreferrer" className="font-bold text-verde underline">
              {projeto.titulo} ↗
            </a>
            <p className="mt-1 text-[15px] leading-snug">
              <span className="font-semibold">Resumo oficial: </span>
              {projeto.ementa ?? "não informado."}
            </p>
            <p className="mt-1 text-sm text-suave">
              Apresentado em {data(projeto.dataApresentacao)} · {projeto.primeiroSignatario ? "primeiro autor" : "coautor"}
              {projeto.situacao ? ` · Situação: ${projeto.situacao}` : ""}
            </p>
          </li>
        ))}
      </ul>
      <Paginacao pagina={projetos.pagina} total={projetos.total} porPagina={projetos.itensPorPagina} href={(p) => `/deputado/${id}/projetos${p > 1 ? `?pagina=${p}` : ""}`} />
    </>
  );
}

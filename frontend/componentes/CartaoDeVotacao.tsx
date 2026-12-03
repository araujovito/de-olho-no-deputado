import Link from "next/link";
import type { ReactNode } from "react";
import type { VotacaoResumo } from "@/lib/api";
import { data, numero } from "@/lib/formato";

export function resultadoDaVotacao(v: VotacaoResumo) {
  if (v.aprovada === true) return "Aprovado";
  if (v.aprovada === false) return "Rejeitado";
  return "Veja a descrição oficial";
}

/** Uma votacao em linguagem simples: o que era, de qual projeto, e como terminou. */
export function CartaoDeVotacao({ votacao: v, extra, link = true }: { votacao: VotacaoResumo; extra?: ReactNode; link?: boolean }) {
  return (
    <article className="rounded-xl border border-linha bg-white p-4">
      <p className="text-sm text-suave">
        {data(v.data)}
        {v.temas.length > 0 && ` · ${v.temas.join(", ")}`}
      </p>
      <h3 className="mt-1 text-base font-bold leading-snug">
        {v.proposicaoTitulo ? `${v.tipoRotulo} · ${v.proposicaoTitulo}` : v.tipoRotulo}
      </h3>
      {v.proposicaoEmenta && (
        <p className="mt-1 text-[15px] leading-snug">
          <span className="font-semibold">Resumo oficial do projeto: </span>
          {v.proposicaoEmenta}
        </p>
      )}
      <p className="mt-2 rounded-lg bg-verde-claro px-3 py-2 text-sm">
        <span className="font-semibold">O que esta votação decidia: </span>
        {v.tipoExplicacao}
      </p>
      <dl className="numeros mt-3 grid grid-cols-2 gap-x-4 gap-y-1 text-sm sm:grid-cols-4">
        <div>
          <dt className="text-suave">Resultado</dt>
          <dd className="font-semibold">{resultadoDaVotacao(v)}</dd>
        </div>
        <div>
          <dt className="text-suave">Sim</dt>
          <dd className="font-semibold">{numero(v.votosSim)}</dd>
        </div>
        <div>
          <dt className="text-suave">Não</dt>
          <dd className="font-semibold">{numero(v.votosNao)}</dd>
        </div>
        <div>
          <dt className="text-suave">Outros</dt>
          <dd className="font-semibold">{numero(v.votosOutros)}</dd>
        </div>
      </dl>
      {extra}
      {link && (
        <p className="mt-3">
          <Link href={`/votacoes/${encodeURIComponent(v.id)}`} className="font-semibold text-verde underline">
            Ver como a bancada do Rio votou
          </Link>
        </p>
      )}
    </article>
  );
}

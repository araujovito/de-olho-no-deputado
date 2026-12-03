"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { lerSeguidos } from "@/componentes/Seguir";
import type { Meta, Perfil } from "@/lib/api";
import { periodoPadrao } from "@/lib/periodo";

const moeda = new Intl.NumberFormat("pt-BR", { style: "currency", currency: "BRL" });
const MESES = ["janeiro", "fevereiro", "março", "abril", "maio", "junho", "julho", "agosto", "setembro", "outubro", "novembro", "dezembro"];

type Estado = { situacao: "carregando" } | { situacao: "pronto"; perfis: Perfil[]; falhas: number };

/**
 * Deputados que a pessoa segue. A lista vive no navegador (localStorage); por isso esta
 * pagina busca os dados no proprio navegador, pela rota /api que a frente repassa.
 */
export default function Seguindo() {
  const [estado, setEstado] = useState<Estado>({ situacao: "carregando" });

  useEffect(() => {
    let cancelado = false;
    const ids = lerSeguidos();
    async function carregar() {
      // Mesmo mes que a tela inicial abre: o ultimo ja encerrado, nao o corrente pela metade.
      const meta = (await (await fetch("/api/meta")).json()) as Meta;
      const { ano, mes } = periodoPadrao(meta);
      return Promise.allSettled(
        ids.map(async (id) => {
          const resposta = await fetch(`/api/deputados/${id}?ano=${ano}&mes=${mes}`);
          if (!resposta.ok) throw new Error(String(resposta.status));
          return (await resposta.json()) as Perfil;
        }),
      );
    }
    carregar()
      .catch(() => ids.map(() => ({ status: "rejected" as const, reason: null })))
      .then((resultados) => {
        if (cancelado) return;
        const perfis = resultados.flatMap((r) => (r.status === "fulfilled" ? [r.value] : []));
        setEstado({ situacao: "pronto", perfis, falhas: resultados.length - perfis.length });
      });
    return () => {
      cancelado = true;
    };
  }, []);

  return (
    <>
      <h1 className="text-2xl font-bold leading-tight sm:text-3xl">Deputados que você segue</h1>
      <p className="mt-2 text-suave">
        A lista fica guardada só neste navegador. Não pedimos cadastro e não sabemos quem você segue.
      </p>

      {estado.situacao === "carregando" && (
        <p role="status" className="mt-6 text-suave">
          Carregando…
        </p>
      )}

      {estado.situacao === "pronto" && estado.perfis.length === 0 && estado.falhas === 0 && (
        <div className="mt-6 rounded-xl border border-linha bg-white p-6 text-center">
          <p>Você ainda não segue ninguém.</p>
          <p className="mt-1 text-sm text-suave">Abra a página de um deputado e toque em &quot;Seguir&quot;.</p>
          <Link href="/" className="mt-4 inline-block rounded-lg bg-verde px-4 py-2.5 font-semibold text-white">
            Ver a lista de deputados
          </Link>
        </div>
      )}

      {estado.situacao === "pronto" && estado.falhas > 0 && (
        <p role="alert" className="mt-4 rounded-lg border border-linha bg-white p-3 text-sm">
          Não conseguimos carregar {estado.falhas === 1 ? "1 deputado" : `${estado.falhas} deputados`} agora. Tente de novo em instantes.
        </p>
      )}

      {estado.situacao === "pronto" && (
        <ul className="mt-4 space-y-3">
          {estado.perfis.map((perfil) => (
            <li key={perfil.deputado.id}>
              <Link href={`/deputado/${perfil.deputado.id}?periodo=${perfil.ano}-${perfil.mes}`} className="block rounded-xl border border-linha bg-white p-4 no-underline hover:border-verde-medio">
                <p className="font-bold">{perfil.deputado.nome}</p>
                <p className="text-sm text-suave">
                  {perfil.deputado.partido ?? "sem partido"} · {MESES[perfil.mes - 1]} de {perfil.ano}
                </p>
                <p className="numeros mt-2 text-2xl font-extrabold">{moeda.format(perfil.totalDoMes)}</p>
                <p className="numeros text-sm text-suave">Média da bancada no mês: {moeda.format(perfil.mediaDaBancadaNoMes)}</p>
                {perfil.bemAcimaDaMedia && (
                  <p className="mt-2 rounded-lg border border-aviso/30 bg-aviso-fundo px-3 py-2 text-sm text-aviso">
                    <span aria-hidden="true">ⓘ </span>Gasto acima da média da bancada neste mês — veja os documentos originais.
                  </p>
                )}
              </Link>
            </li>
          ))}
        </ul>
      )}
    </>
  );
}

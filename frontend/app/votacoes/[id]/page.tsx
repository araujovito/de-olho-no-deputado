import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { CartaoDeVotacao } from "@/componentes/CartaoDeVotacao";
import { Cartao, Fontes, Foto, Titulo } from "@/componentes/Estrutura";
import { EXPLICACAO_DO_VOTO, Voto } from "@/componentes/Voto";
import { api } from "@/lib/api";
import { data, numero } from "@/lib/formato";

type Props = { params: Promise<{ id: string }> };

export async function generateMetadata({ params }: Props): Promise<Metadata> {
  const detalhe = await api.votacao(decodeURIComponent((await params).id));
  if (!detalhe) return { title: "Votação" };
  const v = detalhe.votacao;
  return {
    title: `${v.proposicaoTitulo ?? v.tipoRotulo} · votação de ${data(v.data)}`,
    description: `Como os deputados federais do Rio de Janeiro votaram: ${v.descricao}`,
  };
}

export default async function Votacao({ params }: Props) {
  const detalhe = await api.votacao(decodeURIComponent((await params).id));
  if (!detalhe) notFound();
  const v = detalhe.votacao;
  // Agrupa na ordem em que a API entregou: por voto, depois por nome.
  const grupos = new Map<string, typeof detalhe.votos>();
  for (const voto of detalhe.votos) {
    grupos.set(voto.voto, [...(grupos.get(voto.voto) ?? []), voto]);
  }

  return (
    <>
      <p className="text-sm">
        <Link href="/votacoes" className="text-verde underline">
          ← Votações
        </Link>
      </p>
      <h1 className="mb-4 mt-2 text-2xl font-bold leading-tight">Como a bancada do Rio votou</h1>

      <CartaoDeVotacao votacao={v} link={false} />

      <Cartao className="mt-4">
        <Titulo>Texto oficial</Titulo>
        {v.objeto && (
          <p className="text-[15px]">
            <span className="font-semibold">O que foi colocado em votação: </span>
            {v.objeto}
          </p>
        )}
        <p className="mt-1 text-[15px]">
          <span className="font-semibold">Resultado registrado: </span>
          {v.descricao}
        </p>
      </Cartao>

      <Cartao className="mt-4">
        <Titulo>Voto de cada deputado do Rio</Titulo>
        {detalhe.votos.length === 0 ? (
          <p className="text-suave">Nenhum deputado do Rio registrou voto nesta votação.</p>
        ) : (
          <>
            <p className="numeros mb-3 flex flex-wrap gap-2 text-sm">
              {detalhe.bancada.map((c) => (
                <span key={c.voto} className="inline-flex items-center gap-1">
                  <Voto voto={c.voto} /> {numero(c.quantidade)}
                </span>
              ))}
            </p>
            {[...grupos.entries()].map(([voto, lista]) => (
              <section key={voto} className="mt-4 first:mt-0">
                <h3 className="flex items-center gap-2 text-sm font-bold">
                  <Voto voto={voto} />
                  <span className="text-suave">
                    {numero(lista.length)} {lista.length === 1 ? "deputado" : "deputados"}
                  </span>
                </h3>
                {EXPLICACAO_DO_VOTO[voto] && <p className="mt-1 text-sm text-suave">{EXPLICACAO_DO_VOTO[voto]}</p>}
                <ul className="mt-2 grid grid-cols-1 gap-2 sm:grid-cols-2">
                  {lista.map((item) => (
                    <li key={item.deputado.id}>
                      <Link href={`/deputado/${item.deputado.id}`} className="flex items-center gap-2 rounded-lg border border-linha p-2 no-underline hover:border-verde-medio">
                        <Foto url={item.deputado.fotoUrl} nome={item.deputado.nome} tamanho={36} />
                        <span className="min-w-0">
                          <span className="block truncate font-medium">{item.deputado.nome}</span>
                          <span className="block text-xs text-suave">{item.partidoNoDia ?? item.deputado.partido ?? "sem partido"} na data da votação</span>
                        </span>
                      </Link>
                    </li>
                  ))}
                </ul>
              </section>
            ))}
          </>
        )}
        <p className="mt-4 text-sm text-suave">
          Quem não aparece não registrou voto: podia estar ausente, licenciado ou fora do mandato nesse dia.
        </p>
      </Cartao>

      <Fontes fontes={detalhe.fontes} />
    </>
  );
}

import type { Metadata } from "next";
import Link from "next/link";
import { CartaoDeVotacao } from "@/componentes/CartaoDeVotacao";
import EscolherDeputados from "@/componentes/EscolherDeputados";
import { Aviso, Cartao, Fontes, Foto, Titulo } from "@/componentes/Estrutura";
import { BotaoCompartilhar } from "@/componentes/Seguir";
import { Voto } from "@/componentes/Voto";
import { api } from "@/lib/api";
import { inteiroDe, numero, percentual, reais, textoDe } from "@/lib/formato";

type Props = { searchParams: Promise<Record<string, string | string[] | undefined>> };

export const metadata: Metadata = {
  title: "Comparar deputados",
  description: "Compare lado a lado o gasto, a participação em votações e os votos de deputados federais do Rio de Janeiro.",
};

export default async function Comparar({ searchParams }: Props) {
  const consulta = await searchParams;
  const [meta, deputados] = await Promise.all([api.meta(), api.deputados()]);
  const conhecidos = new Set(deputados.map((d) => d.id));
  const ids = [...new Set((textoDe(consulta.ids) ?? "").split(",").map(Number).filter((id) => conhecidos.has(id)))].slice(0, 3);
  const anoPedido = inteiroDe(consulta.ano);
  const ano = anoPedido && anoPedido >= meta.primeiroMes.ano && anoPedido <= meta.ultimoMes.ano ? anoPedido : meta.ultimoMes.ano;
  const comparacao = ids.length >= 2 ? await api.comparar(ids, ano) : null;
  const anos = Array.from({ length: meta.ultimoMes.ano - meta.primeiroMes.ano + 1 }, (_, i) => meta.ultimoMes.ano - i);
  const categorias = comparacao
    ? [...new Set(comparacao.deputados.flatMap((d) => d.categorias.map((c) => c.categoria)))]
    : [];
  const colunas = comparacao?.deputados.length === 3 ? "grid-cols-3" : "grid-cols-2";

  return (
    <>
      <h1 className="text-2xl font-bold leading-tight sm:text-3xl">Comparar deputados</h1>
      <p className="mt-2 text-suave">Escolha 2 ou 3 deputados do Rio e veja lado a lado o gasto, a participação e os votos.</p>
      <div className="mt-4">
        <EscolherDeputados deputados={deputados} escolhidos={ids} ano={ano} />
      </div>

      {comparacao && (
        <>
          <div className="mt-4 flex flex-wrap items-center gap-2">
            <BotaoCompartilhar titulo="Comparação de deputados · De Olho no Deputado" texto={comparacao.deputados.map((d) => d.deputado.nome).join(" × ")} />
            <nav aria-label="Ano" className="flex gap-1 text-sm">
              {anos.map((a) => (
                <Link
                  key={a}
                  href={`/comparar?ids=${ids.join(",")}&ano=${a}`}
                  className={`rounded-full border px-3 py-1.5 ${a === ano ? "border-verde bg-verde text-white" : "border-linha bg-white"}`}
                >
                  {a}
                </Link>
              ))}
            </nav>
          </div>

          <Cartao className="mt-4">
            <Titulo>Gasto da cota parlamentar em {comparacao.ano}</Titulo>
            <div className={`grid gap-3 ${colunas}`}>
              {comparacao.deputados.map((c) => (
                <div key={c.deputado.id} className="min-w-0">
                  <Link href={`/deputado/${c.deputado.id}`} className="flex flex-col items-start gap-1 no-underline">
                    <Foto url={c.deputado.fotoUrl} nome={c.deputado.nome} tamanho={48} />
                    <span className="font-bold leading-tight underline">{c.deputado.nome}</span>
                    <span className="text-xs text-suave">{c.deputado.partido ?? "sem partido"}</span>
                  </Link>
                  <p className="numeros mt-2 break-words text-lg font-extrabold sm:text-2xl">{reais(c.totalDoAno)}</p>
                  {comparacao.limiteAnual && (
                    <p className="numeros text-xs text-suave">{percentual(c.totalDoAno, comparacao.limiteAnual)} do limite de 12 meses</p>
                  )}
                </div>
              ))}
            </div>
            <div className="mt-3">
              <Aviso>Quem ficou só parte do ano no mandato naturalmente gastou menos. Veja o período de cada um no perfil.</Aviso>
            </div>
          </Cartao>

          <Cartao className="mt-4">
            <Titulo>Por tipo de gasto</Titulo>
            {categorias.length === 0 && <p className="text-suave">Nenhum lançamento em {comparacao.ano}.</p>}
            <div className="space-y-3">
              {categorias.map((categoria) => (
                <div key={categoria}>
                  <p className="text-sm font-semibold">{categoria}</p>
                  <div className={`numeros grid gap-3 text-sm ${colunas}`}>
                    {comparacao.deputados.map((c) => (
                      <span key={c.deputado.id} className="break-words">
                        {reais(c.categorias.find((x) => x.categoria === categoria)?.total ?? 0)}
                      </span>
                    ))}
                  </div>
                </div>
              ))}
            </div>
          </Cartao>

          <Cartao className="mt-4">
            <Titulo>Participação e projetos</Titulo>
            <div className={`grid gap-3 text-sm ${colunas}`}>
              {comparacao.deputados.map((c) => (
                <div key={c.deputado.id} className="numeros">
                  <p className="font-semibold">{c.deputado.nome}</p>
                  <p>
                    Votou em {numero(c.participacao.votou)} de {numero(c.participacao.votacoes)} votações nominais
                    {c.participacao.votacoes > 0 ? ` (${percentual(c.participacao.votou, c.participacao.votacoes)})` : ""}
                  </p>
                  <p>{numero(c.proposicoes)} projetos na legislatura</p>
                </div>
              ))}
            </div>
            <p className="mt-3 text-sm text-suave">
              Conta só as votações realizadas enquanto cada um estava no mandato. Quantidade de projetos não mede qualidade.
            </p>
          </Cartao>

          <h2 className="mb-3 mt-6 text-lg font-bold">Como votaram nos projetos mais recentes de {comparacao.ano}</h2>
          {comparacao.votacoes.length === 0 && <p className="text-suave">Nenhuma votação do texto principal de projetos em {comparacao.ano}.</p>}
          <div className="space-y-3">
            {comparacao.votacoes.map((v) => (
              <CartaoDeVotacao
                key={v.votacao.id}
                votacao={v.votacao}
                extra={
                  <ul className="mt-3 space-y-1 text-sm">
                    {comparacao.deputados.map((c, i) => (
                      <li key={c.deputado.id} className="flex items-center justify-between gap-2">
                        <span className="font-medium">{c.deputado.nome}</span>
                        <Voto voto={v.votos[i]} />
                      </li>
                    ))}
                  </ul>
                }
              />
            ))}
          </div>

          <Fontes fontes={comparacao.fontes} />
        </>
      )}
    </>
  );
}

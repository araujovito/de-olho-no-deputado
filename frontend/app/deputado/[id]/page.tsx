import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { BarraDoLimite, ListaDeCategorias } from "@/componentes/Barras";
import { CartaoDeVotacao } from "@/componentes/CartaoDeVotacao";
import { Aviso, Cartao, Fontes, Foto, Titulo, situacaoDoMandato } from "@/componentes/Estrutura";
import GraficoMensal from "@/componentes/GraficoMensal";
import { BotaoCompartilhar, BotaoSeguir } from "@/componentes/Seguir";
import { Voto } from "@/componentes/Voto";
import { api } from "@/lib/api";
import { data, dataEHora, inteiroDe, mesEAno, nomeDoMes, numero, percentual, reais, textoDe } from "@/lib/formato";
import { lerPeriodo, opcoesDePeriodo, periodoPadrao } from "@/lib/periodo";

type Props = {
  params: Promise<{ id: string }>;
  searchParams: Promise<Record<string, string | string[] | undefined>>;
};

async function carregar({ params, searchParams }: Props) {
  const id = inteiroDe((await params).id);
  if (!id) notFound();
  const meta = await api.meta();
  const lido = lerPeriodo(textoDe((await searchParams).periodo), meta);
  // O perfil e sempre de um mes. Se chegar um ano inteiro (vindo da lista), usa o mes padrao.
  const periodo = lido.mes === null ? periodoPadrao(meta) : { ano: lido.ano, mes: lido.mes };
  const perfil = await api.perfil(id, periodo);
  if (!perfil) notFound();
  return { id, meta, perfil };
}

export async function generateMetadata(props: Props): Promise<Metadata> {
  const { perfil } = await carregar(props);
  const descricao = `${perfil.deputado.nome} (${perfil.deputado.partido ?? "sem partido"}-${perfil.deputado.uf}) usou ${reais(perfil.totalDoMes)} da cota parlamentar em ${mesEAno(perfil.mes, perfil.ano)}. Veja com o quê, e confira na fonte oficial.`;
  return { title: perfil.deputado.nome, description: descricao, openGraph: { title: perfil.deputado.nome, description: descricao } };
}

export default async function PaginaDoDeputado(props: Props) {
  const { id, meta, perfil } = await carregar(props);
  const d = perfil.deputado;
  const chave = `${perfil.ano}-${perfil.mes}`;
  const [votos, projetos] = await Promise.all([
    api.votosDoDeputado(id, { tipo: "TEXTO_PRINCIPAL", itens: 3 }),
    api.proposicoesDoDeputado(id, { itens: 3 }),
  ]);
  const p = perfil.participacao;

  return (
    <>
      <header className="flex items-center gap-4">
        <Foto url={d.fotoUrl} nome={d.nome} tamanho={88} />
        <div className="min-w-0">
          <h1 className="text-2xl font-bold leading-tight">{d.nome}</h1>
          <p className="text-suave">
            {d.partido ?? "sem partido"} · {d.uf} · {situacaoDoMandato(d)}
          </p>
          {perfil.email && (
            <a href={`mailto:${perfil.email}`} className="break-all text-sm text-verde underline">
              {perfil.email}
            </a>
          )}
        </div>
      </header>

      <div className="mt-4 flex flex-wrap items-center gap-2">
        <BotaoSeguir id={id} nome={d.nome} />
        <BotaoCompartilhar titulo={`${d.nome} · De Olho no Deputado`} texto={`Quanto ${d.nome} gastou da cota parlamentar em ${mesEAno(perfil.mes, perfil.ano)}`} />
        <Link href={`/comparar?ids=${id}`} className="rounded-lg border border-linha bg-white px-4 py-2.5 text-sm font-semibold">
          Comparar
        </Link>
      </div>

      <Cartao className="mt-6">
        <form method="get" className="mb-4 flex items-end gap-2">
          <label className="flex-1 text-sm font-semibold">
            Mês
            <select name="periodo" defaultValue={chave} className="mt-1 w-full rounded-lg border border-linha bg-white px-3 py-2.5 text-base">
              {opcoesDePeriodo(meta).map((grupo) => (
                <optgroup key={grupo.ano} label={String(grupo.ano)}>
                  {grupo.opcoes.slice(1).map((o) => (
                    <option key={o.valor} value={o.valor}>
                      {o.rotulo}
                    </option>
                  ))}
                </optgroup>
              ))}
            </select>
          </label>
          <button type="submit" className="rounded-lg bg-verde px-4 py-2.5 font-semibold text-white">
            Ver
          </button>
        </form>

        <p className="text-sm font-semibold uppercase tracking-wide text-verde">
          Quanto gastou da cota parlamentar em {mesEAno(perfil.mes, perfil.ano)}
        </p>
        <p className="numeros mt-1 text-4xl font-extrabold tracking-tight sm:text-5xl">{reais(perfil.totalDoMes)}</p>
        <div className="mt-3">
          <BarraDoLimite valor={perfil.totalDoMes} limite={perfil.limiteMensal} rotuloDoLimite="Limite mensal da cota" />
        </div>
        <p className="numeros mt-2 text-sm text-suave">
          {numero(perfil.notasNoMes)} lançamentos no mês. Média da bancada do Rio no mesmo mês: {reais(perfil.mediaDaBancadaNoMes)}.
        </p>
        {perfil.bemAcimaDaMedia && (
          <div className="mt-3">
            <Aviso>Gasto acima da média da bancada neste mês — veja os documentos originais abaixo. Isso não indica irregularidade.</Aviso>
          </div>
        )}
        <p className="mt-4">
          <Link href={`/deputado/${id}/notas?periodo=${chave}`} className="inline-block rounded-lg bg-verde px-4 py-2.5 font-semibold text-white">
            Ver todas as notas do mês
          </Link>
        </p>
      </Cartao>

      <Cartao className="mt-4">
        <Titulo>Com o que gastou em {nomeDoMes(perfil.mes)}</Titulo>
        <ListaDeCategorias categorias={perfil.categoriasDoMes} vazio="Nenhum lançamento neste mês." />
      </Cartao>

      <Cartao className="mt-4">
        <Titulo>Maiores notas do mês</Titulo>
        {perfil.maioresNotas.length === 0 ? (
          <p className="text-suave">Nenhum lançamento neste mês.</p>
        ) : (
          <ul className="divide-y divide-linha">
            {perfil.maioresNotas.slice(0, 5).map((nota) => (
              <li key={nota.id} className="py-3 first:pt-0 last:pb-0">
                <div className="flex items-baseline justify-between gap-3">
                  <span className="font-semibold">{nota.fornecedor ?? "Fornecedor não informado"}</span>
                  <span className="numeros whitespace-nowrap font-bold">{reais(nota.valorLiquido)}</span>
                </div>
                <p className="text-sm text-suave">
                  {nota.categoria} · {data(nota.data)}
                </p>
                {nota.urlDocumento && (
                  <a href={nota.urlDocumento} target="_blank" rel="noopener noreferrer" className="text-sm font-semibold text-verde underline">
                    Ver o documento original ↗
                  </a>
                )}
              </li>
            ))}
          </ul>
        )}
      </Cartao>

      <Cartao className="mt-4">
        <Titulo>Mês a mês em {perfil.ano}</Titulo>
        <p className="numeros mb-2 text-suave">
          Total no ano até agora: <strong className="text-tinta">{reais(perfil.totalDoAno)}</strong>
        </p>
        <GraficoMensal meses={perfil.meses} limite={perfil.limiteMensal} mesEmDestaque={perfil.mes} />
        <details className="mt-2 text-sm">
          <summary className="cursor-pointer font-semibold text-verde">Ver os valores em tabela</summary>
          <table className="numeros mt-2 w-full">
            <caption className="sr-only">Gasto por mês em {perfil.ano}</caption>
            <tbody>
              {perfil.meses.map((m) => (
                <tr key={m.mes} className="border-t border-linha">
                  <th scope="row" className="py-1 text-left font-normal">
                    <Link href={`/deputado/${id}?periodo=${perfil.ano}-${m.mes}`} className="underline">
                      {nomeDoMes(m.mes)}
                    </Link>
                  </th>
                  <td className="py-1 text-right">{reais(m.total)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </details>
        <p className="mt-3 text-sm text-suave">
          O que sobra da cota em um mês pode ser usado nos seguintes, dentro do mesmo ano. Por isso um mês acima da linha não
          significa que o limite foi ultrapassado.
        </p>
      </Cartao>

      <Cartao className="mt-4">
        <Titulo>Quem mais recebeu em {perfil.ano}</Titulo>
        {perfil.fornecedoresDoAno.length === 0 ? (
          <p className="text-suave">Nenhum lançamento neste ano.</p>
        ) : (
          <ol className="divide-y divide-linha">
            {perfil.fornecedoresDoAno.map((f, i) => (
              <li key={i} className="flex items-baseline justify-between gap-3 py-2">
                <span>
                  <span className="font-medium">{f.nome ?? "Não informado"}</span>
                  <span className="block text-xs text-suave">
                    {f.documento ? `${f.documento} · ` : ""}
                    {numero(f.notas)} {f.notas === 1 ? "lançamento" : "lançamentos"}
                  </span>
                </span>
                <span className="numeros whitespace-nowrap font-semibold">{reais(f.total)}</span>
              </li>
            ))}
          </ol>
        )}
      </Cartao>

      <Cartao className="mt-4">
        <Titulo>Como votou</Titulo>
        {p.votacoes > 0 ? (
          <p className="numeros">
            Em {p.ano}, registrou voto em <strong>{numero(p.votou)}</strong> de <strong>{numero(p.votacoes)}</strong> votações
            nominais do Plenário ({percentual(p.votou, p.votacoes)}) realizadas enquanto estava no mandato.
          </p>
        ) : (
          <p className="text-suave">Não houve votação nominal do Plenário em {p.ano} enquanto estava no mandato.</p>
        )}
        <p className="mt-1 text-sm text-suave">
          Só contam votações em que cada deputado registra o voto. Ausência pode ter motivo justificado (missão oficial, licença
          médica), que este número não distingue.
        </p>
        <div className="mt-4 space-y-3">
          {votos.itens.map((v) => (
            <CartaoDeVotacao
              key={v.votacao.id}
              votacao={v.votacao}
              extra={
                <p className="mt-3 flex items-center gap-2 text-sm">
                  <span className="font-semibold">Voto de {d.nome}:</span> <Voto voto={v.voto} />
                </p>
              }
            />
          ))}
        </div>
        {votos.total > 0 && (
          <p className="mt-4">
            <Link href={`/deputado/${id}/votos`} className="font-semibold text-verde underline">
              Ver os {numero(votos.total)} votos no texto principal de projetos
            </Link>
          </p>
        )}
      </Cartao>

      <Cartao className="mt-4">
        <Titulo>Projetos que apresentou</Titulo>
        {projetos.total === 0 ? (
          <p className="text-suave">Nenhum projeto de lei, PEC ou similar apresentado nesta legislatura.</p>
        ) : (
          <>
            <p className="numeros mb-3 text-suave">
              {numero(projetos.total)} {projetos.total === 1 ? "projeto" : "projetos"} nesta legislatura, como autor ou coautor.
            </p>
            <ul className="space-y-3">
              {projetos.itens.map((projeto) => (
                <li key={projeto.id}>
                  <a href={projeto.url} target="_blank" rel="noopener noreferrer" className="font-semibold text-verde underline">
                    {projeto.titulo} ↗
                  </a>
                  <p className="text-[15px] leading-snug">{projeto.ementa ?? "Sem resumo oficial."}</p>
                  <p className="text-sm text-suave">
                    Apresentado em {data(projeto.dataApresentacao)}
                    {projeto.situacao ? ` · ${projeto.situacao}` : ""}
                  </p>
                </li>
              ))}
            </ul>
            <p className="mt-4">
              <Link href={`/deputado/${id}/projetos`} className="font-semibold text-verde underline">
                Ver todos os projetos
              </Link>
            </p>
          </>
        )}
      </Cartao>

      {perfil.mandato.length > 0 && (
        <p className="mt-4 text-sm text-suave">
          Período no exercício do mandato nesta legislatura:{" "}
          {perfil.mandato.map((m) => `${data(m.inicio)} a ${m.fim ? data(m.fim) : "hoje"}`).join("; ")}.
        </p>
      )}

      <Fontes fontes={perfil.fontes} atualizadoEm={dataEHora(perfil.atualizadoEm)} />
    </>
  );
}

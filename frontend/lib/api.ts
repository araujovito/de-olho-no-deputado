// Tipos e chamadas da API Java. Os tipos espelham os registros de br.dev.deolho.api.Dto.

const API = process.env.API_URL ?? "http://127.0.0.1:8796";

export type DeputadoResumo = {
  id: number;
  nome: string;
  partido: string | null;
  uf: string;
  fotoUrl: string | null;
  situacao: string | null;
  condicaoEleitoral: string | null;
  emExercicio: boolean;
};
export type Fonte = { rotulo: string; url: string };
export type ValorPorCategoria = { categoria: string; total: number; notas: number };
export type Nota = {
  id: number;
  ano: number;
  mes: number;
  categoria: string;
  tipoDespesa: string;
  fornecedor: string | null;
  fornecedorDocumento: string | null;
  data: string | null;
  numeroDocumento: string | null;
  valorDocumento: number;
  valorGlosa: number;
  valorLiquido: number;
  urlDocumento: string | null;
};
export type Participacao = { ano: number; votou: number; votacoes: number };
export type LinhaDoRanking = {
  posicao: number;
  deputado: DeputadoResumo;
  total: number;
  notas: number;
  percentualDoLimite: number | null;
  bemAcimaDaMedia: boolean;
  noMandatoNoPeriodo: boolean;
};
export type Ranking = {
  ano: number;
  mes: number | null;
  categoria: string | null;
  criterio: string;
  totalDaBancada: number;
  media: number;
  limite: number | null;
  limiteDescricao: string | null;
  atualizadoEm: string | null;
  itens: LinhaDoRanking[];
  fontes: Fonte[];
};
export type Perfil = {
  deputado: DeputadoResumo;
  nomeCivil: string | null;
  email: string | null;
  mandato: { inicio: string; fim: string | null }[];
  ano: number;
  mes: number;
  totalDoMes: number;
  totalDoAno: number;
  limiteMensal: number | null;
  mediaDaBancadaNoMes: number;
  bemAcimaDaMedia: boolean;
  notasNoMes: number;
  categoriasDoMes: ValorPorCategoria[];
  categoriasDoAno: ValorPorCategoria[];
  meses: { mes: number; total: number }[];
  maioresNotas: Nota[];
  fornecedoresDoAno: { nome: string | null; documento: string | null; total: number; notas: number }[];
  participacao: Participacao;
  proposicoes: number;
  atualizadoEm: string | null;
  fontes: Fonte[];
};
export type Pagina<T> = { itens: T[]; pagina: number; itensPorPagina: number; total: number };
export type VotacaoResumo = {
  id: string;
  data: string;
  tipo: string;
  tipoRotulo: string;
  tipoExplicacao: string;
  descricao: string;
  objeto: string | null;
  aprovada: boolean | null;
  votosSim: number;
  votosNao: number;
  votosOutros: number;
  proposicaoId: number | null;
  proposicaoTitulo: string | null;
  proposicaoEmenta: string | null;
  temas: string[];
};
export type VotacaoDetalhe = {
  votacao: VotacaoResumo;
  votos: { deputado: DeputadoResumo; voto: string; partidoNoDia: string | null }[];
  bancada: { voto: string; quantidade: number }[];
  fontes: Fonte[];
};
export type VotoDoDeputado = { votacao: VotacaoResumo; voto: string };
export type ProposicaoResumo = {
  id: number;
  titulo: string;
  ementa: string | null;
  dataApresentacao: string | null;
  situacao: string | null;
  url: string;
  primeiroSignatario: boolean;
};
export type Comparacao = {
  ano: number;
  limiteAnual: number | null;
  deputados: {
    deputado: DeputadoResumo;
    totalDoAno: number;
    notas: number;
    categorias: ValorPorCategoria[];
    participacao: Participacao;
    proposicoes: number;
  }[];
  votacoes: { votacao: VotacaoResumo; votos: string[] }[];
  fontes: Fonte[];
};
export type Meta = {
  uf: string;
  legislatura: number;
  limiteMensal: number | null;
  limiteFonte: string;
  limiteConferidoEm: string;
  primeiroMes: { ano: number; mes: number };
  ultimoMes: { ano: number; mes: number };
  categorias: string[];
  temas: string[];
  deputados: number;
  emExercicio: number;
  notas: number;
  votacoes: number;
  atualizadoEm: string | null;
};
export type Sincronizacao = {
  id: number;
  origem: string;
  iniciadaEm: string;
  concluidaEm: string | null;
  tarefasTotal: number;
  tarefasFeitas: number;
  registrosNovos: number;
  registrosAlterados: number;
  erros: number;
};

export class ErroDaApi extends Error {
  constructor(
    public status: number,
    mensagem: string,
  ) {
    super(mensagem);
  }
}

type Parametros = Record<string, string | number | null | undefined>;

function montar(caminho: string, parametros?: Parametros) {
  const url = new URL(`${API}/api/${caminho}`);
  for (const [chave, valor] of Object.entries(parametros ?? {})) {
    if (valor !== null && valor !== undefined && valor !== "") url.searchParams.set(chave, String(valor));
  }
  return url;
}

/**
 * Busca na API a partir do servidor do Next. O resultado fica guardado por 5 minutos: os
 * dados mudam uma vez por dia, entao nao ha por que consultar a API a cada visita.
 * Devolve null em 404, para a pagina responder "nao encontrado" em vez de quebrar.
 */
async function buscar<T>(caminho: string, parametros?: Parametros): Promise<T | null> {
  const resposta = await fetch(montar(caminho, parametros), { next: { revalidate: 300 } });
  if (resposta.status === 404) return null;
  if (!resposta.ok) {
    const corpo = await resposta.json().catch(() => null);
    throw new ErroDaApi(resposta.status, corpo?.detail ?? "A consulta não pôde ser concluída.");
  }
  return resposta.json();
}

async function exigir<T>(caminho: string, parametros?: Parametros): Promise<T> {
  const valor = await buscar<T>(caminho, parametros);
  if (valor === null) throw new ErroDaApi(404, "Não encontrado");
  return valor;
}

export const api = {
  meta: () => exigir<Meta>("meta"),
  sincronizacoes: () => exigir<Sincronizacao[]>("sincronizacoes"),
  deputados: () => exigir<DeputadoResumo[]>("deputados"),
  ranking: (p: { ano: number; mes?: number | null; categoria?: string | null; ordem?: string }) =>
    exigir<Ranking>("ranking", p),
  perfil: (id: number, p: { ano?: number; mes?: number }) => buscar<Perfil>(`deputados/${id}`, p),
  notas: (id: number, p: { ano: number; mes?: number | null; categoria?: string | null; pagina?: number }) =>
    exigir<Pagina<Nota>>(`deputados/${id}/despesas`, p),
  votosDoDeputado: (id: number, p: { tema?: string | null; tipo?: string | null; pagina?: number; itens?: number }) =>
    exigir<Pagina<VotoDoDeputado>>(`deputados/${id}/votos`, p),
  proposicoesDoDeputado: (id: number, p: { pagina?: number; itens?: number }) =>
    exigir<Pagina<ProposicaoResumo>>(`deputados/${id}/proposicoes`, p),
  votacoes: (p: { tema?: string | null; tipo?: string | null; pagina?: number }) =>
    exigir<Pagina<VotacaoResumo>>("votacoes", p),
  votacao: (id: string) => buscar<VotacaoDetalhe>(`votacoes/${encodeURIComponent(id)}`),
  comparar: (ids: number[], ano?: number, tema?: string | null) =>
    buscar<Comparacao>("comparar", { ids: ids.join(","), ano, tema }),
};

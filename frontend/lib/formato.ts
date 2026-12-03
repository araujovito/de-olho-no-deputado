const moeda = new Intl.NumberFormat("pt-BR", { style: "currency", currency: "BRL" });
const moedaCurta = new Intl.NumberFormat("pt-BR", { style: "currency", currency: "BRL", maximumFractionDigits: 0 });
const inteiro = new Intl.NumberFormat("pt-BR");

export const MESES = [
  "janeiro", "fevereiro", "março", "abril", "maio", "junho",
  "julho", "agosto", "setembro", "outubro", "novembro", "dezembro",
];

export const reais = (valor: number) => moeda.format(valor);
export const reaisSemCentavos = (valor: number) => moedaCurta.format(valor);
export const numero = (valor: number) => inteiro.format(valor);
export const nomeDoMes = (mes: number) => MESES[mes - 1];
export const mesEAno = (mes: number, ano: number) => `${MESES[mes - 1]} de ${ano}`;

/** "2026-11-09" -> "09/11/2026", sem passar por fuso horario. */
export function data(iso: string | null) {
  if (!iso) return "sem data";
  const [ano, mes, dia] = iso.slice(0, 10).split("-");
  return `${dia}/${mes}/${ano}`;
}

export function dataEHora(iso: string | null) {
  if (!iso) return "ainda não houve";
  return new Intl.DateTimeFormat("pt-BR", {
    dateStyle: "short",
    timeStyle: "short",
    timeZone: "America/Sao_Paulo",
  }).format(new Date(iso));
}

export function percentual(parte: number, todo: number) {
  if (!todo) return "0%";
  return `${Math.round((parte / todo) * 100)}%`;
}

/** Le um numero inteiro de um parametro de URL; devolve undefined se nao for um. */
export function inteiroDe(valor: string | string[] | undefined) {
  const texto = Array.isArray(valor) ? valor[0] : valor;
  return texto && /^\d{1,9}$/.test(texto) ? Number(texto) : undefined;
}

export function textoDe(valor: string | string[] | undefined) {
  const texto = Array.isArray(valor) ? valor[0] : valor;
  return texto?.trim() ? texto.trim() : undefined;
}

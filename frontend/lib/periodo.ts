import type { Meta } from "./api";
import { MESES } from "./formato";

export type Periodo = { ano: number; mes: number | null };

/**
 * O mes que a tela abre por padrao: o ultimo mes ja encerrado.
 *
 * O mes corrente esta sempre pela metade, e mostra-lo primeiro faria todo mundo parecer
 * ter gasto pouco. Se ainda nao ha dado de mes encerrado, vale o ultimo que tiver.
 */
export function periodoPadrao(meta: Meta, hoje = new Date()): { ano: number; mes: number } {
  const partes = new Intl.DateTimeFormat("en-CA", { timeZone: "America/Sao_Paulo", year: "numeric", month: "numeric" })
    .formatToParts(hoje);
  const anoAtual = Number(partes.find((p) => p.type === "year")!.value);
  const mesAtual = Number(partes.find((p) => p.type === "month")!.value);
  const { ano, mes } = meta.ultimoMes;
  const ehOMesCorrente = ano === anoAtual && mes === mesAtual;
  const temMesAnterior = ano > meta.primeiroMes.ano || mes > meta.primeiroMes.mes;
  if (ehOMesCorrente && temMesAnterior) {
    return mes === 1 ? { ano: ano - 1, mes: 12 } : { ano, mes: mes - 1 };
  }
  return { ano, mes };
}

/** "2026-11" -> novembro de 2026; "2026" -> o ano inteiro. Qualquer outra coisa cai no padrao. */
export function lerPeriodo(valor: string | undefined, meta: Meta): Periodo {
  const casou = valor?.match(/^(\d{4})(?:-(\d{1,2}))?$/);
  if (!casou) return periodoPadrao(meta);
  const ano = Number(casou[1]);
  const mes = casou[2] ? Number(casou[2]) : null;
  const dentro =
    ano >= meta.primeiroMes.ano &&
    ano <= meta.ultimoMes.ano &&
    (mes === null ||
      (mes >= 1 &&
        mes <= 12 &&
        (ano > meta.primeiroMes.ano || mes >= meta.primeiroMes.mes) &&
        (ano < meta.ultimoMes.ano || mes <= meta.ultimoMes.mes)));
  return dentro ? { ano, mes } : periodoPadrao(meta);
}

export const chaveDoPeriodo = (p: Periodo) => (p.mes === null ? `${p.ano}` : `${p.ano}-${p.mes}`);

export const nomeDoPeriodo = (p: Periodo) => (p.mes === null ? `${p.ano}` : `${MESES[p.mes - 1]} de ${p.ano}`);

/** Opcoes do seletor: cada ano inteiro, seguido dos seus meses, do mais recente para o mais antigo. */
export function opcoesDePeriodo(meta: Meta) {
  const grupos: { ano: number; opcoes: { valor: string; rotulo: string }[] }[] = [];
  for (let ano = meta.ultimoMes.ano; ano >= meta.primeiroMes.ano; ano--) {
    const ultimo = ano === meta.ultimoMes.ano ? meta.ultimoMes.mes : 12;
    const primeiro = ano === meta.primeiroMes.ano ? meta.primeiroMes.mes : 1;
    const opcoes = [{ valor: `${ano}`, rotulo: `${ano} inteiro` }];
    for (let mes = ultimo; mes >= primeiro; mes--) {
      opcoes.push({ valor: `${ano}-${mes}`, rotulo: `${MESES[mes - 1]} de ${ano}` });
    }
    grupos.push({ ano, opcoes });
  }
  return grupos;
}

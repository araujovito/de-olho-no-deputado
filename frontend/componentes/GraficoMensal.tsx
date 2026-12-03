"use client";

import { Bar, BarChart, CartesianGrid, Cell, ReferenceLine, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";

// Uma letra por mes: doze rotulos de tres letras nao cabem na largura de um celular.
const INICIAIS = ["J", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D"];
const NOMES = ["janeiro", "fevereiro", "março", "abril", "maio", "junho", "julho", "agosto", "setembro", "outubro", "novembro", "dezembro"];
const moeda = new Intl.NumberFormat("pt-BR", { style: "currency", currency: "BRL" });

type Props = {
  meses: { mes: number; total: number }[];
  limite: number | null;
  mesEmDestaque: number;
};

/**
 * Gasto mes a mes no ano, com a linha do limite mensal.
 * A tabela equivalente fica logo abaixo do grafico, na pagina, para leitor de tela e para
 * quem prefere numero.
 */
export default function GraficoMensal({ meses, limite, mesEmDestaque }: Props) {
  const porMes = new Map(meses.map((m) => [m.mes, m.total]));
  const dados = INICIAIS.map((rotulo, i) => ({ rotulo, nome: NOMES[i], mes: i + 1, total: porMes.get(i + 1) ?? 0 }));
  return (
    <div className="h-56 w-full" aria-hidden="true">
      <ResponsiveContainer width="100%" height="100%">
        <BarChart data={dados} margin={{ top: 16, right: 8, left: 0, bottom: 0 }}>
          <CartesianGrid vertical={false} stroke="#dfe4e2" />
          <XAxis dataKey="mes" tickFormatter={(mes: number) => INICIAIS[mes - 1]} tickLine={false} axisLine={false} fontSize={12} interval={0} />
          <YAxis
            width={44}
            tickLine={false}
            axisLine={false}
            fontSize={12}
            tickFormatter={(v: number) => (v === 0 ? "0" : `${Math.round(v / 1000)} mil`)}
          />
          <Tooltip
            cursor={{ fill: "#e7f0ea" }}
            formatter={(valor) => [moeda.format(Number(valor)), "Gasto"]}
            labelFormatter={(mes) => NOMES[Number(mes) - 1] ?? ""}
          />
          {limite && (
            <ReferenceLine
              y={limite}
              stroke="#1c2321"
              strokeDasharray="5 4"
              label={{ value: "limite mensal", position: "insideTopRight", fontSize: 11, fill: "#1c2321" }}
            />
          )}
          <Bar dataKey="total" radius={[4, 4, 0, 0]} isAnimationActive={false}>
            {dados.map((d) => (
              <Cell key={d.mes} fill={d.mes === mesEmDestaque ? "#14532d" : "#8fb9a0"} />
            ))}
          </Bar>
        </BarChart>
      </ResponsiveContainer>
    </div>
  );
}

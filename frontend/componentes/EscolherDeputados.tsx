"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import type { DeputadoResumo } from "@/lib/api";

/** Escolha de 2 ou 3 deputados. A escolha vai para a URL, entao o link da comparacao pode ser compartilhado. */
export default function EscolherDeputados({ deputados, escolhidos, ano }: { deputados: DeputadoResumo[]; escolhidos: number[]; ano: number }) {
  const router = useRouter();
  const [ids, setIds] = useState<string[]>([String(escolhidos[0] ?? ""), String(escolhidos[1] ?? ""), String(escolhidos[2] ?? "")]);
  const validos = [...new Set(ids.filter(Boolean))];

  function trocar(posicao: number, valor: string) {
    setIds((atual) => atual.map((id, i) => (i === posicao ? valor : id)));
  }

  function comparar(evento: React.FormEvent) {
    evento.preventDefault();
    if (validos.length >= 2) router.push(`/comparar?ids=${validos.join(",")}&ano=${ano}`);
  }

  return (
    <form onSubmit={comparar} className="grid grid-cols-1 gap-3 rounded-xl border border-linha bg-white p-4 sm:grid-cols-3">
      {[0, 1, 2].map((posicao) => (
        <label key={posicao} className="text-sm font-semibold">
          {posicao === 2 ? "3º deputado (opcional)" : `${posicao + 1}º deputado`}
          <select
            value={ids[posicao]}
            onChange={(e) => trocar(posicao, e.target.value)}
            className="mt-1 w-full rounded-lg border border-linha bg-white px-3 py-2.5 text-base"
          >
            <option value="">Escolha</option>
            {deputados.map((d) => (
              <option key={d.id} value={d.id}>
                {d.nome} ({d.partido ?? "sem partido"}){d.emExercicio ? "" : " · fora do exercício"}
              </option>
            ))}
          </select>
        </label>
      ))}
      <button
        type="submit"
        disabled={validos.length < 2}
        className="rounded-lg bg-verde px-4 py-2.5 font-semibold text-white disabled:bg-linha disabled:text-suave sm:col-span-3"
      >
        {validos.length < 2 ? "Escolha pelo menos 2 deputados" : "Comparar"}
      </button>
    </form>
  );
}

import type { ValorPorCategoria } from "@/lib/api";
import { numero, percentual, reais } from "@/lib/formato";

/**
 * Barra do gasto contra o limite da cota. O numero e a porcentagem vem sempre escritos:
 * a barra ajuda a comparar, mas ninguem precisa dela (nem da cor) para entender.
 */
export function BarraDoLimite({ valor, limite, rotuloDoLimite }: { valor: number; limite: number | null; rotuloDoLimite: string }) {
  if (!limite) return null;
  const largura = Math.max(0, Math.min(100, (valor / limite) * 100));
  const passou = valor > limite;
  return (
    <div>
      <div
        role="img"
        aria-label={`${percentual(valor, limite)} do limite de ${reais(limite)}`}
        className="h-3 overflow-hidden rounded-full bg-linha"
      >
        <div
          className={passou ? "h-full bg-tinta" : "h-full bg-verde-medio"}
          style={{ width: `${largura}%`, backgroundImage: passou ? "repeating-linear-gradient(45deg, transparent 0 6px, rgba(255,255,255,.35) 6px 9px)" : undefined }}
        />
      </div>
      <p className="numeros mt-1 text-sm text-suave">
        {percentual(valor, limite)} do {rotuloDoLimite.toLowerCase()} ({reais(limite)})
        {passou && " · acima do limite do mês, o que é possível quando sobra saldo de meses anteriores"}
      </p>
    </div>
  );
}

/** Lista de categorias com barra proporcional a maior delas. */
export function ListaDeCategorias({ categorias, vazio }: { categorias: ValorPorCategoria[]; vazio: string }) {
  if (categorias.length === 0) return <p className="text-suave">{vazio}</p>;
  const maior = Math.max(...categorias.map((c) => Math.abs(c.total)), 1);
  const total = categorias.reduce((soma, c) => soma + c.total, 0);
  return (
    <ul className="space-y-3">
      {categorias.map((c) => (
        <li key={c.categoria}>
          <div className="flex items-baseline justify-between gap-3">
            <span className="font-medium">{c.categoria}</span>
            <span className="numeros whitespace-nowrap font-semibold">{reais(c.total)}</span>
          </div>
          <div className="mt-1 h-2 rounded-full bg-linha" aria-hidden="true">
            <div className="h-full rounded-full bg-verde-medio" style={{ width: `${Math.max(0, (c.total / maior) * 100)}%` }} />
          </div>
          <p className="numeros text-xs text-suave">
            {total > 0 ? `${percentual(c.total, total)} do total · ` : ""}
            {numero(c.notas)} {c.notas === 1 ? "lançamento" : "lançamentos"}
          </p>
        </li>
      ))}
    </ul>
  );
}

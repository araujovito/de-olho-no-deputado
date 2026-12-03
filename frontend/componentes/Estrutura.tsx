import Link from "next/link";
import type { ReactNode } from "react";
import type { Fonte } from "@/lib/api";

const NAVEGACAO = [
  { href: "/", rotulo: "Gastos" },
  { href: "/votacoes", rotulo: "Votações" },
  { href: "/comparar", rotulo: "Comparar" },
  { href: "/seguindo", rotulo: "Seguindo" },
  { href: "/como-funciona", rotulo: "Como funciona" },
];

export function Cabecalho() {
  return (
    <header className="border-b border-linha bg-white">
      <div className="mx-auto max-w-3xl px-4 py-3">
        <Link href="/" className="flex items-center gap-2 font-bold text-verde no-underline">
          <span aria-hidden="true" className="grid size-7 place-items-center rounded-full bg-verde text-sm text-white">
            ◉
          </span>
          De Olho no Deputado
          <span className="ml-auto rounded-full bg-verde-claro px-2 py-0.5 text-xs font-semibold tracking-wide">
            RIO DE JANEIRO
          </span>
        </Link>
        <nav aria-label="Seções" className="-mx-1 mt-2 flex gap-1 overflow-x-auto text-sm">
          {NAVEGACAO.map((item) => (
            <Link
              key={item.href}
              href={item.href}
              className="whitespace-nowrap rounded-md px-2 py-1.5 font-medium text-tinta hover:bg-verde-claro"
            >
              {item.rotulo}
            </Link>
          ))}
        </nav>
      </div>
    </header>
  );
}

export function Rodape() {
  return (
    <footer className="mt-12 border-t border-linha bg-white">
      <div className="mx-auto max-w-3xl space-y-2 px-4 py-6 text-sm text-suave">
        <p>
          Projeto independente, sem ligação com a Câmara dos Deputados nem com partidos. Os valores são registros
          oficiais da cota parlamentar. <strong>Gasto alto não é irregularidade</strong>: é um convite para conferir o
          documento original.
        </p>
        <p>
          <Link href="/como-funciona" className="underline">
            Como funciona, fontes e limites
          </Link>
        </p>
      </div>
    </footer>
  );
}

export function Cartao({ children, className = "" }: { children: ReactNode; className?: string }) {
  return <section className={`rounded-xl border border-linha bg-white p-4 ${className}`}>{children}</section>;
}

export function Titulo({ children }: { children: ReactNode }) {
  return <h2 className="mb-3 text-lg font-bold">{children}</h2>;
}

/** Faixa de observacao: usada para contexto, nunca para acusar. */
export function Aviso({ children }: { children: ReactNode }) {
  return (
    <p className="rounded-lg border border-aviso/30 bg-aviso-fundo px-3 py-2 text-sm text-aviso">
      <span aria-hidden="true">ⓘ </span>
      {children}
    </p>
  );
}

/** Todo bloco de numeros termina com a lista de onde conferir. */
export function Fontes({ fontes, atualizadoEm }: { fontes: Fonte[]; atualizadoEm?: string | null }) {
  return (
    <div className="mt-4 border-t border-linha pt-3 text-sm text-suave">
      <p className="font-semibold text-tinta">Confira na fonte oficial</p>
      <ul className="mt-1 space-y-1">
        {fontes.map((fonte) => (
          <li key={fonte.url}>
            <a href={fonte.url} target="_blank" rel="noopener noreferrer" className="text-verde underline">
              {fonte.rotulo} ↗
            </a>
          </li>
        ))}
      </ul>
      {atualizadoEm !== undefined && <p className="mt-2">Última conferência com a Câmara: {atualizadoEm}</p>}
    </div>
  );
}

export function Foto({ url, nome, tamanho = 56 }: { url: string | null; nome: string; tamanho?: number }) {
  const estilo = { width: tamanho, height: tamanho };
  if (!url) {
    return (
      <span aria-hidden="true" style={estilo} className="grid shrink-0 place-items-center rounded-full bg-verde-claro font-bold text-verde">
        {nome.slice(0, 1)}
      </span>
    );
  }
  // Foto oficial servida pela propria Camara; <img> simples, sem otimizador, para nao
  // copiar nem redistribuir a imagem.
  // eslint-disable-next-line @next/next/no-img-element
  return (
    <img
      src={url}
      alt=""
      loading="lazy"
      style={estilo}
      className="shrink-0 rounded-full border border-linha bg-fundo object-cover object-top"
    />
  );
}

/** Situacao do mandato em palavras, para quem nao esta mais (ou ainda nao esta) em exercicio. */
export function situacaoDoMandato(deputado: { emExercicio: boolean; situacao: string | null; condicaoEleitoral: string | null }) {
  if (deputado.emExercicio) {
    return deputado.condicaoEleitoral === "Suplente" ? "Em exercício (suplente)" : "Em exercício";
  }
  return `Fora do exercício${deputado.situacao ? ` · ${deputado.situacao}` : ""}`;
}

export function Paginacao({ pagina, total, porPagina, href }: { pagina: number; total: number; porPagina: number; href: (pagina: number) => string }) {
  const paginas = Math.max(1, Math.ceil(total / porPagina));
  if (paginas <= 1) return null;
  return (
    <nav aria-label="Páginas" className="mt-4 flex items-center justify-between text-sm">
      {pagina > 1 ? (
        <Link href={href(pagina - 1)} className="rounded-md border border-linha bg-white px-3 py-2 font-medium">
          ← Anterior
        </Link>
      ) : (
        <span />
      )}
      <span className="text-suave">
        Página {pagina} de {paginas}
      </span>
      {pagina < paginas ? (
        <Link href={href(pagina + 1)} className="rounded-md border border-linha bg-white px-3 py-2 font-medium">
          Próxima →
        </Link>
      ) : (
        <span />
      )}
    </nav>
  );
}

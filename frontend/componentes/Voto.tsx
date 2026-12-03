/**
 * Como o deputado votou. Cada voto tem um simbolo e a palavra escrita, alem do tom: da
 * para distinguir sem enxergar cor. Verde e cinza, nunca verde e vermelho, para "Nao" nao
 * parecer "errado".
 */
const ESTILO: Record<string, { simbolo: string; classe: string }> = {
  Sim: { simbolo: "✓", classe: "bg-verde text-white" },
  "Não": { simbolo: "✕", classe: "bg-tinta text-white" },
  "Abstenção": { simbolo: "○", classe: "border border-tinta bg-white text-tinta" },
  "Obstrução": { simbolo: "⊘", classe: "border border-tinta bg-white text-tinta" },
  "Artigo 17": { simbolo: "–", classe: "border border-linha bg-fundo text-suave" },
};

export const EXPLICACAO_DO_VOTO: Record<string, string> = {
  "Abstenção": "Estava presente e escolheu não votar nem sim nem não.",
  "Obstrução": "Recusou-se a votar para tentar impedir a votação, estratégia prevista no regimento.",
  "Artigo 17": "Presidia a sessão; quem preside não vota, pelo artigo 17 do regimento.",
};

export function Voto({ voto }: { voto: string }) {
  if (!voto) {
    return (
      <span className="inline-flex items-center gap-1 rounded-full border border-dashed border-suave px-2 py-0.5 text-sm text-suave">
        Sem voto registrado
      </span>
    );
  }
  const estilo = ESTILO[voto] ?? { simbolo: "·", classe: "border border-linha bg-white text-tinta" };
  return (
    <span
      title={EXPLICACAO_DO_VOTO[voto]}
      className={`inline-flex items-center gap-1 whitespace-nowrap rounded-full px-2 py-0.5 text-sm font-semibold ${estilo.classe}`}
    >
      <span aria-hidden="true">{estilo.simbolo}</span>
      {voto}
    </span>
  );
}

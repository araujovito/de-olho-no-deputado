import { ImageResponse } from "next/og";
import { api } from "@/lib/api";
import { mesEAno, reais } from "@/lib/formato";
import { periodoPadrao } from "@/lib/periodo";

// O card que aparece quando o link do perfil e colado no WhatsApp, Instagram ou LinkedIn.
export const alt = "Gasto da cota parlamentar do deputado";
export const size = { width: 1200, height: 630 };
export const contentType = "image/png";

export default async function Card({ params }: { params: Promise<{ id: string }> }) {
  const id = Number((await params).id);
  const meta = await api.meta();
  const perfil = Number.isInteger(id) ? await api.perfil(id, periodoPadrao(meta)) : null;

  return new ImageResponse(
    (
      <div style={{ width: "100%", height: "100%", display: "flex", flexDirection: "column", justifyContent: "space-between", background: "#ffffff", padding: 64, fontFamily: "sans-serif", color: "#1c2321" }}>
        <div style={{ display: "flex", alignItems: "center", fontSize: 32, fontWeight: 700, color: "#14532d" }}>De Olho no Deputado · Rio de Janeiro</div>
        {perfil ? (
          <div style={{ display: "flex", alignItems: "center", gap: 48 }}>
            {perfil.deputado.fotoUrl && (
              // eslint-disable-next-line @next/next/no-img-element
              <img src={perfil.deputado.fotoUrl} alt="" width={220} height={280} style={{ borderRadius: 24, objectFit: "cover" }} />
            )}
            <div style={{ display: "flex", flexDirection: "column" }}>
              <div style={{ fontSize: 56, fontWeight: 800, lineHeight: 1.1 }}>{perfil.deputado.nome}</div>
              <div style={{ fontSize: 30, color: "#5b6663", marginTop: 8 }}>
                {`${perfil.deputado.partido ?? "sem partido"} · cota parlamentar em ${mesEAno(perfil.mes, perfil.ano)}`}
              </div>
              <div style={{ fontSize: 92, fontWeight: 800, color: "#14532d", marginTop: 24 }}>{reais(perfil.totalDoMes)}</div>
            </div>
          </div>
        ) : (
          <div style={{ fontSize: 56, fontWeight: 800 }}>Quanto cada deputado do Rio gastou, e como votou</div>
        )}
        <div style={{ display: "flex", fontSize: 26, color: "#5b6663" }}>Dados oficiais da Câmara dos Deputados. Gasto alto não é irregularidade.</div>
      </div>
    ),
    size,
  );
}

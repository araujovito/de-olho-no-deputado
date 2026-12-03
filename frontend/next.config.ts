import type { NextConfig } from "next";

// Endereco da API Java. Dentro do Docker e o nome do servico; fora, a porta local.
const API = process.env.API_URL ?? "http://127.0.0.1:8796";

const config: NextConfig = {
  // Gera um servidor enxuto em .next/standalone, que e o que a imagem Docker copia.
  output: "standalone",
  async rewrites() {
    // O navegador nunca fala direto com a API: passa por aqui. So /api e repassado, entao
    // a rota interna de sincronizacao (/interno) nao fica exposta pela frente.
    return [{ source: "/api/:caminho*", destination: `${API}/api/:caminho*` }];
  },
  async headers() {
    return [
      {
        source: "/:caminho*",
        headers: [
          { key: "X-Content-Type-Options", value: "nosniff" },
          { key: "Referrer-Policy", value: "strict-origin-when-cross-origin" },
          { key: "X-Frame-Options", value: "DENY" },
        ],
      },
    ];
  },
};

export default config;

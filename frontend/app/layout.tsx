import type { Metadata, Viewport } from "next";
import type { ReactNode } from "react";
import { Cabecalho, Rodape } from "@/componentes/Estrutura";
import "./globals.css";

export const metadata: Metadata = {
  metadataBase: new URL(process.env.SITE_URL ?? "http://localhost:3100"),
  title: { default: "De Olho no Deputado · Rio de Janeiro", template: "%s · De Olho no Deputado" },
  description:
    "Quanto cada deputado federal do Rio de Janeiro gastou da cota parlamentar, com o quê, e como votou. Em português simples, com a fonte oficial ao lado de cada número.",
};

export const viewport: Viewport = { width: "device-width", initialScale: 1, themeColor: "#14532d" };

export default function Layout({ children }: { children: ReactNode }) {
  return (
    <html lang="pt-BR">
      <body className="font-sans antialiased">
        <a href="#conteudo" className="sr-only focus:not-sr-only focus:absolute focus:m-2 focus:rounded focus:bg-white focus:p-2">
          Pular para o conteúdo
        </a>
        <Cabecalho />
        <main id="conteudo" className="mx-auto max-w-3xl px-4 py-6">
          {children}
        </main>
        <Rodape />
      </body>
    </html>
  );
}

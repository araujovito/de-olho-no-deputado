"use client";

import { useEffect, useState } from "react";

/**
 * "Seguir" sem cadastro: a lista de deputados fica so no navegador da pessoa
 * (localStorage). Nada e enviado ao servidor, entao nao ha dado pessoal para proteger.
 */
const CHAVE = "deolho:seguindo";

export function lerSeguidos(): number[] {
  try {
    const lista = JSON.parse(localStorage.getItem(CHAVE) ?? "[]");
    return Array.isArray(lista) ? lista.filter((id) => Number.isInteger(id)) : [];
  } catch {
    // localStorage bloqueado ou com valor estragado: comeca do zero em vez de quebrar a pagina.
    return [];
  }
}

function gravarSeguidos(ids: number[]) {
  try {
    localStorage.setItem(CHAVE, JSON.stringify(ids));
    return true;
  } catch {
    return false;
  }
}

export function BotaoSeguir({ id, nome }: { id: number; nome: string }) {
  const [seguindo, setSeguindo] = useState<boolean | null>(null);
  const [falhou, setFalhou] = useState(false);

  useEffect(() => setSeguindo(lerSeguidos().includes(id)), [id]);

  function alternar() {
    const atual = lerSeguidos();
    const novo = atual.includes(id) ? atual.filter((x) => x !== id) : [...atual, id];
    if (gravarSeguidos(novo)) {
      setSeguindo(novo.includes(id));
    } else {
      setFalhou(true);
    }
  }

  return (
    <>
      <button
        type="button"
        onClick={alternar}
        disabled={seguindo === null}
        aria-pressed={seguindo ?? false}
        className={`rounded-lg px-4 py-2.5 text-sm font-semibold ${
          seguindo ? "border border-verde bg-white text-verde" : "bg-verde text-white"
        }`}
      >
        {seguindo ? `✓ Seguindo ${nome}` : `Seguir ${nome}`}
      </button>
      {falhou && (
        <p role="alert" className="text-sm text-suave">
          Seu navegador não permitiu guardar a lista (modo privado?).
        </p>
      )}
    </>
  );
}

export function BotaoCompartilhar({ titulo, texto }: { titulo: string; texto: string }) {
  const [copiado, setCopiado] = useState(false);

  async function compartilhar() {
    const url = window.location.href;
    // No celular abre o menu do sistema (WhatsApp, Instagram...). No computador, copia o link.
    if (navigator.share) {
      try {
        await navigator.share({ title: titulo, text: texto, url });
      } catch {
        // a pessoa fechou o menu: nada a fazer
      }
      return;
    }
    try {
      await navigator.clipboard.writeText(url);
      setCopiado(true);
      setTimeout(() => setCopiado(false), 2500);
    } catch {
      window.prompt("Copie o link:", url);
    }
  }

  return (
    <button type="button" onClick={compartilhar} className="rounded-lg border border-linha bg-white px-4 py-2.5 text-sm font-semibold">
      {copiado ? "Link copiado ✓" : "Compartilhar"}
    </button>
  );
}

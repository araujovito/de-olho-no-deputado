"use client";

export default function Erro({ reset }: { error: Error; reset: () => void }) {
  return (
    <div className="py-10 text-center">
      <h1 className="text-2xl font-bold">Não conseguimos carregar os dados agora</h1>
      <p className="mt-2 text-suave">
        O problema é nosso, não seu. Os dados continuam disponíveis nas fontes oficiais da Câmara dos Deputados.
      </p>
      <button type="button" onClick={reset} className="mt-4 rounded-lg bg-verde px-4 py-2.5 font-semibold text-white">
        Tentar de novo
      </button>
    </div>
  );
}

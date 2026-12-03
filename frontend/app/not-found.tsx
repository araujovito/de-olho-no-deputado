import Link from "next/link";

export default function NaoEncontrado() {
  return (
    <div className="py-10 text-center">
      <h1 className="text-2xl font-bold">Não encontramos esta página</h1>
      <p className="mt-2 text-suave">O endereço pode estar errado, ou o deputado não é da bancada do Rio nesta legislatura.</p>
      <Link href="/" className="mt-4 inline-block rounded-lg bg-verde px-4 py-2.5 font-semibold text-white">
        Ver a lista de deputados
      </Link>
    </div>
  );
}

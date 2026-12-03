#!/usr/bin/env python3
"""Confere os totais gravados no banco contra o arquivo anual oficial da cota.

Para cada deputado e mes de um ano, compara tres somas:
  - banco:   soma de valor_liquido (ja com a regra do sinal aplicada);
  - api:     soma de valor_liquido_api (o campo como a API devolveu);
  - arquivo: soma de vlrLiquido no Ano-AAAA.csv.zip da Camara.

O arquivo traz a "complementacao do auxilio-moradia" com valor negativo, enquanto o portal
da Camara a soma como gasto. Por isso a comparacao e feita duas vezes: com tudo, e sem
esse tipo de lancamento.

Uso:  ferramentas/conciliar.py 2024
Precisa do ambiente local no ar (docker compose up) e de acesso a internet.
"""
import csv
import io
import subprocess
import sys
import urllib.request
import zipfile
from collections import defaultdict
from decimal import Decimal

ano = int(sys.argv[1]) if len(sys.argv) > 1 else 2024

MORADIA = "AUXÍLIO-MORADIA"
sql = (
    "copy (select deputado_id, mes, sum(valor_liquido), sum(valor_liquido_api), count(*), "
    f"coalesce(sum(valor_liquido) filter (where tipo_despesa not like '%{MORADIA}%'), 0) "
    f"from despesa where ano = {ano} group by 1, 2) to stdout with csv"
)
saida = subprocess.run(
    ["docker", "compose", "exec", "-T", "db", "psql", "-U", "deolho", "-d", "deolho", "-Atc", sql],
    check=True, capture_output=True, text=True,
).stdout
banco, api, linhas_banco, banco_sem_moradia = {}, {}, {}, {}
for dep, mes, liquido, liquido_api, n, sem_moradia in csv.reader(io.StringIO(saida)):
    chave = (int(dep), int(mes))
    banco[chave], api[chave], linhas_banco[chave] = Decimal(liquido), Decimal(liquido_api), int(n)
    banco_sem_moradia[chave] = Decimal(sem_moradia)
deputados = {dep for dep, _ in banco}

url = f"https://www.camara.leg.br/cotas/Ano-{ano}.csv.zip"
pedido = urllib.request.Request(url, headers={"User-Agent": "de-olho-no-deputado (conciliacao)"})
with urllib.request.urlopen(pedido, timeout=300) as resposta:
    pacote = zipfile.ZipFile(io.BytesIO(resposta.read()))
arquivo, linhas_arquivo, arquivo_sem_moradia = defaultdict(Decimal), defaultdict(int), defaultdict(Decimal)
with pacote.open(pacote.namelist()[0]) as f:
    for r in csv.DictReader(io.TextIOWrapper(f, encoding="utf-8-sig"), delimiter=";"):
        if r["ideCadastro"].isdigit() and int(r["ideCadastro"]) in deputados:
            chave = (int(r["ideCadastro"]), int(r["numMes"]))
            valor = Decimal(r["vlrLiquido"].replace(",", ".") or "0")
            arquivo[chave] += valor
            if MORADIA not in r["txtDescricao"]:
                arquivo_sem_moradia[chave] += valor
            linhas_arquivo[chave] += 1

chaves = sorted(set(banco) | set(arquivo))
iguais = sum(1 for c in chaves if banco.get(c, 0) == arquivo.get(c, 0))
api_iguais = sum(1 for c in chaves if api.get(c, 0) == arquivo.get(c, 0))
mesmas_linhas = sum(1 for c in chaves if linhas_banco.get(c, 0) == linhas_arquivo.get(c, 0))
print(f"Ano {ano}: {len(deputados)} deputados, {len(chaves)} pares deputado-mes")
print(f"  linhas: banco {sum(linhas_banco.values())}, arquivo {sum(linhas_arquivo.values())}; "
      f"mesma quantidade em {mesmas_linhas} pares")
print(f"  total:  banco R$ {sum(banco.values()):,.2f} | arquivo R$ {sum(arquivo.values()):,.2f} | "
      f"API sem correcao R$ {sum(api.values()):,.2f}")
print(f"  pares em que o banco bate com o arquivo, ao centavo: {iguais} de {len(chaves)}")
print(f"  pares em que a API sem correcao bate com o arquivo:  {api_iguais} de {len(chaves)}")
sem = sum(1 for c in chaves if banco_sem_moradia.get(c, 0) == arquivo_sem_moradia.get(c, 0))
print(f"  idem, deixando o auxilio-moradia de fora dos dois lados:  {sem} de {len(chaves)}")
banco, arquivo = banco_sem_moradia, arquivo_sem_moradia
print("  maiores diferencas restantes (sem auxilio-moradia):")
diferentes = [c for c in chaves if banco.get(c, 0) != arquivo.get(c, 0)]
for c in sorted(diferentes, key=lambda c: -abs(banco.get(c, 0) - arquivo.get(c, 0)))[:15]:
    print(f"    deputado {c[0]} mes {c[1]:02d}: banco {banco.get(c, 0)} ({linhas_banco.get(c, 0)} linhas) "
          f"x arquivo {arquivo.get(c, 0)} ({linhas_arquivo.get(c, 0)} linhas)")

"""Recalcula a análise a partir dos registros numéricos, sem modelos ou banco."""
import json
import math
import shutil
import statistics
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent


def compare(a, b, path="resumo"):
    if isinstance(a, dict) and isinstance(b, dict) and a.keys() == b.keys():
        for key in a:
            compare(a[key], b[key], f"{path}.{key}")
    elif isinstance(a, list) and isinstance(b, list) and len(a) == len(b):
        for i, (x, y) in enumerate(zip(a, b)):
            compare(x, y, f"{path}[{i}]")
    elif isinstance(a, float) and isinstance(b, float) and math.isclose(a, b, abs_tol=1e-9, rel_tol=1e-8):
        return
    elif a != b:
        raise ValueError(f"Divergência em {path}: {a!r} / {b!r}")


def main():
    with tempfile.TemporaryDirectory() as tmp:
        work = Path(tmp)
        for filename in ("analisar.py", "coletar.py", "resumir_geracao.py"):
            shutil.copyfile(ROOT / filename, work / filename)
        for name, count in [("recuperacao-final", 600), ("respostas-final", 900),
                            ("avaliacoes-final", 1500), ("chamadas-juiz", 3130)]:
            src = ROOT / "dados" / (name + ".jsonl")
            records = [json.loads(line) for line in src.read_text(encoding="utf8").splitlines()]
            if len(records) != count:
                raise ValueError(f"{name}: esperados {count} registros")
            if name == "recuperacao-final":
                times = {}
                for row in records:
                    key = row["corpus_id"], row["condition"]
                    result = row["result"]
                    times.setdefault(key, []).append(result["retrievalMs"] + (result["rerankMs"] or 0))
                if len(times) != 12 or any(len(group) != 50 for group in times.values()):
                    raise ValueError("Distribuição inesperada de consultas")
                for key, values in sorted(times.items()):
                    print(*key, statistics.median(values), "ms")
            shutil.copyfile(src, work / src.name)
        for script in ("analisar.py", "resumir_geracao.py"):
            subprocess.run([sys.executable, "-X", "utf8", script], cwd=work, check=True)
        for filename in ("resumo-final.json", "geracao-operacional-final.json"):
            saved = json.loads((ROOT / "resultados" / filename).read_text(encoding="utf8"))
            current = json.loads((work / filename).read_text(encoding="utf8"))
            if filename.startswith("geracao"):
                # Quebras de linha do Git variam entre sistemas operacionais.
                saved.pop("source_sha256", None)
                current.pop("source_sha256", None)
            compare(saved, current, filename)
        print("As estatísticas recalculadas conferem com os resultados publicados.")


if __name__ == "__main__":
    main()

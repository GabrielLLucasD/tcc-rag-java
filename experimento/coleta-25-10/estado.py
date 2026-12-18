"""Resumo leve da execução; não imprime perguntas nem respostas completas."""
import collections, json
from pathlib import Path
ROOT=Path(__file__).resolve().parent

def count(name):
    path=ROOT/name
    if not path.exists():return 0
    with path.open(encoding='utf-8') as src:return sum(bool(line.strip()) and line.endswith('\n') for line in src)

for name in ('andamento-recuperacao.json','andamento-coleta.json','andamento-avaliacao.json'):
    path=ROOT/name
    if path.exists():
        try:print(name, json.loads(path.read_text(encoding='utf-8')))
        except json.JSONDecodeError:print(name,'sendo atualizado')
print('Consultas finais:',count('recuperacao-final.jsonl'),'/600')
print('Respostas finais:',count('respostas-final.jsonl'),'/900')
print('Avaliações lógicas finais:',count('avaliacoes-final.jsonl'),'/1500')
print('Respostas do piloto:',count('respostas-pilot.jsonl'),'/108')
print('Repetições adicionais:',count('respostas-pilot-repeticao-1.jsonl')+count('respostas-pilot-repeticao-2.jsonl'),'/36')
path=ROOT/'resultados/RESULTADOS-COLETA.md'
print('Relatório final:',str(path) if path.exists() else 'ainda não produzido')

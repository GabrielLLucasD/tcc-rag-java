"""Banco proposto pelo assistente, com referências verificáveis; sem revisão humana presumida."""
import collections, hashlib, json, re
from pathlib import Path
ROOT=Path(__file__).resolve().parent
PAGES=json.loads((ROOT/'fontes-extraidas.json').read_text(encoding='utf-8'))
DOCS={'lazzaro':'45465-Lazzaro-final.pdf','silva':'46010-Silva-final.pdf','valio':'45935-Valio-final.pdf',
      'guia':'guia-alimentar-para-a-populacao-brasileira_2014-1.pdf','emag':'EMAG.pdf'}
ITEMS=[]

def add(doc,typ,question,points,spec,multi=False):
    corpus='astronomia' if doc in ('lazzaro','silva','valio') else ('alimentacao' if doc=='guia' else 'acessibilidade')
    prefix={'astronomia':'AST','alimentacao':'ALI','acessibilidade':'ACE'}[corpus]
    number=sum(q['corpus_id']==corpus for q in ITEMS)+1
    qid=f'{prefix}{number:03}'
    evidence=[]
    for item in spec:
        source,page,anchor,length=(doc,*item) if len(item)==3 else item
        p=next(p for p in PAGES if p['file']==DOCS[source] and p['pdf_page']==page)
        text=re.sub(r'(\w)-\s+(\w)',r'\1\2',p['text'])
        start=text.index(anchor)
        # Estender até final da frase em vez de cortar uma condição no meio.
        end=min(len(text),start+length)
        stop=re.search(r'[.!?](?:\s|$)',text[end:])
        if stop and end<len(text):end+=stop.end()
        evidence.append({'id':f'{qid}-E{len(evidence)+1}','file':p['file'],'pdf_page':page,'text':text[start:end].strip()})
    ITEMS.append({'question_id':qid,'corpus_id':corpus,'document':doc,'split':'final','type':typ,
        'question':question,'required_points':points.split(' || '),'reference_answer':points.replace(' || ',' '),
        'evidence':evidence,'evidence_requirement':'multipla' if multi else 'unica',
        'formulation':'proxima' if number%2 else 'parafraseada',
        'review_status':'source_checked','review_agent':'Codex: elaboração e conferência contra passagens documentais',
        'independent_human_review':False,'question_generation':{'tool':'Codex','method':'elaboração documental com auxílio de LLM'}})

# Astronomia: 17 itens de Lazzaro, 17 de Silva e 16 de Valio.
add('lazzaro','factual','O que são os NEO na classificação de pequenos corpos do Sistema Solar?',
    'São objetos em órbita próxima da Terra, do inglês Near Earth Objects.',[(3,'Considerando a sua localização',650)])
add('lazzaro','factual','Em que região se localizam os objetos transnetunianos?',
    'Em órbitas além de Netuno.',[(3,'Considerando a sua localização',650)])
add('lazzaro','factual','O que são planetesimais no modelo de formação por aglutinação descrito no artigo?',
    'São corpos de metros a alguns quilômetros formados pela aglutinação de corpos menores.',[(6,'A segunda, também formulada',1150)])
add('lazzaro','factual','Qual é a principal característica orbital que distingue um satélite dos corpos que orbitam diretamente o Sol?',
    'O satélite orbita um planeta, em vez de orbitar diretamente o Sol.',[(4,'O Sistema Solar também',650)])
add('lazzaro','enumeracao','Quais são os três critérios da União Astronômica Internacional para um corpo ser classificado como planeta do Sistema Solar?',
    'Orbitar o Sol. || Ter massa suficiente para atingir equilíbrio hidrostático, com forma aproximadamente redonda. || Ter esvaziado a região vizinha à sua órbita.',[(2,'De acordo com a União',850)])
add('lazzaro','enumeracao','Em quais três famílias o texto divide as teorias sobre a formação do Sistema Solar?',
    'Turbulentas, catastróficas e nebulares.',[(5,'A procura por um modelo',550)])
add('lazzaro','enumeracao','Além de conter gelos, qual condição orbital permite atividade cometária e quais dois estados explicam a falta de atividade após passagens próximas ao Sol?',
    'A órbita deve levar o corpo a temperaturas que permitam volatilizar seus gelos. || Um cometa morto esgotou seus voláteis. || Um cometa dormente tem crosta que impede o calor de volatilizar os gelos internos.',[(3,'É necessário que o corpo',300),(4,'o gelo não é volatilizado',1000)],True)
add('lazzaro','numerica','Segundo Lazzaro, qual fração da massa total do Sistema Solar está concentrada no Sol?',
    '99,8% da massa total.',[(2,'A principal característica do Sol',480)])
add('lazzaro','comparacao','Qual critério distingue um planeta de um planeta anão, apesar de ambos orbitarem o Sol e terem forma aproximadamente redonda?',
    'O planeta esvaziou a região vizinha à sua órbita; o planeta anão não.',[(2,'De acordo com a União',500),(3,'Outra caixa, criada',550)],True)
add('lazzaro','comparacao','Como os planetas terrestres e os gigantes diferem em tamanho e composição predominante?',
    'Os terrestres são relativamente pequenos e compostos basicamente de rochas e metais. || Os gigantes são maiores e compostos de materiais mais leves, como hidrogênio e hélio, em forma de gás, gelo e líquido.',[(3,'Os quatro planetas mais próximos',1050)])
add('lazzaro','comparacao','Qual é a diferença de aparência entre pequenos corpos ativos e inativos?',
    'Os inativos têm aparência pontual, semelhante à de uma estrela. || Os ativos têm aparência difusa, com coma e às vezes cauda.',[(3,'Se considerarmos sua aparência',700)])
add('lazzaro','comparacao','Como diferem os anéis principais de Saturno e os de Júpiter em composição e aspecto óptico?',
    'Os de Saturno são largos, opticamente espessos e formados por partículas de gelo de água. || Os de Júpiter são extensos, muito tênues e formados basicamente por grãos de silicato micrométricos.',[(4,'Os anéis de Saturno são largos',900)])
add('lazzaro','explicacao','Por que o inventário dos corpos do Sistema Solar é apresentado como incompleto?',
    'O sistema não é estático nem fechado: colisões geram fragmentos, objetos interestelares podem atravessá-lo e novos objetos são descobertos.',[(2,'Antes de passar a descrever',1000)])
add('lazzaro','explicacao','Por que os planetesimais entre Marte e Júpiter não se reuniram em outro planeta, segundo a explicação apresentada?',
    'A rápida formação de Júpiter gerou perturbações que elevaram as excentricidades e as velocidades dos encontros, favorecendo fragmentação em vez de acreção.',[(6,'Vale aqui mencionar',850)])
add('lazzaro','explicacao','Por que a ausência de atividade não basta para concluir que um pequeno corpo se formou na região interna do Sistema Solar?',
    'Um corpo com gelos só apresenta atividade se atingir temperaturas que os volatilizem. || Corpos formados nas regiões externas também podem estar mortos, sem voláteis, ou dormentes, com crosta que impede sua volatilização.',[(3,'Por fim, outra forma',1000),(4,'o gelo não é volatilizado',1050)],True)
add('lazzaro','aplicacao','Um corpo orbita o Sol, tem forma aproximadamente redonda e não esvaziou a vizinhança de sua órbita. Em qual classe ele se enquadra e qual critério impede classificá-lo como planeta?',
    'Planeta anão. || Ele não satisfaz o critério de esvaziar a região vizinha à órbita.',[(2,'De acordo com a União',600),(3,'Outra caixa, criada',550)],True)
add('lazzaro','aplicacao','Ao encontrar um satélite em órbita muito inclinada e excêntrica, qual origem seria compatível com a hipótese apresentada no artigo?',
    'Captura pela gravidade do planeta após sua formação.',[(4,'Origens diversas são invocadas',900)])

add('silva','factual','O que é a linha de neve no disco protoplanetário?',
    'É a fronteira entre regiões com vapor de água e gelo sólido.',[(4,'Acredita-se que durante',1350)])
add('silva','factual','O que significa a massa de isolamento de seixos?',
    'É a massa em que o núcleo cria uma barreira de pressão que interrompe a acumulação de seixos e inicia a contração da envoltória gasosa.',[(5,'A acreção de seixos, no entanto',750)])
add('silva','factual','O que caracteriza um planeta errante?',
    'É um planeta que não orbita nenhuma estrela.',[(6,'Além de colisões',700)])
add('silva','enumeracao','Quais quatro métodos de detecção de exoplanetas são descritos no artigo?',
    'Trânsito planetário, velocidade radial, microlente gravitacional e imagem direta.',[(8,'Mais de 98%',1200),(9,'netário pode atuar',750)],True)
add('silva','enumeracao','Quais são os dois principais reservatórios de origem dos cometas apresentados no texto?',
    'O Cinturão de Kuiper e a Nuvem de Oort.',[(7,'Os cometas são corpos menores',850)])
add('silva','numerica','Qual é a massa aproximada de isolamento de seixos mencionada para núcleos de planetas gigantes?',
    'Cerca de 10 massas terrestres.',[(5,'A acreção de seixos, no entanto',750)])
add('silva','numerica','Entre quais distâncias do Sol se estende o Cinturão de Kuiper descrito no artigo?',
    'De aproximadamente 30 a 50 unidades astronômicas.',[(7,'O Cinturão de Kuiper é uma região',1600)])
add('silva','comparacao','Como diferem a composição dos planetesimais próximos ao Sol e o processo favorecido para formar embriões gigantes além da linha de neve?',
    'Próximo ao Sol, os planetesimais são compostos de ferro e rocha. || Além da linha de neve, os seixos com gelo são maiores e sua acreção é especialmente eficiente para formar embriões gigantes.',[(4,'A composição dos planetesimais',650),(5,'A acreção de seixos foi',1100)],True)
add('silva','comparacao','Como diferem os processos descritos para o crescimento dos embriões de Júpiter e para a origem da Lua?',
    'O embrião de Júpiter cresceu principalmente por acreção de seixos. || A Lua teria se formado da consolidação de detritos de um impacto gigante entre a Terra e um embrião do tamanho de Marte.',[(5,'A acreção de seixos foi',900),(6,'5 Origem da Lua',1100)],True)
add('silva','comparacao','Por que gigantes gasosos e gigantes de gelo têm quantidades diferentes de gás apesar de possuírem núcleos semelhantes?',
    'Núcleos de crescimento rápido acumularam muito gás, formando gigantes gasosos. || Núcleos de crescimento lento capturaram menos gás antes da dissipação do disco, formando gigantes de gelo.',[(6,'Os planetas gigantes gasosos',1200)])
add('silva','explicacao','Como a posição em relação à linha de neve ajuda a explicar a eficiência da acreção de seixos na formação dos embriões gigantes?',
    'Em regiões frias, a água condensa em gelo e os planetesimais contêm gelo e rocha. || Além da linha de neve, o gelo torna os seixos maiores, favorecendo sua acreção; perto do Sol, a evaporação reduz o tamanho dos grãos e torna o processo mais lento.',[(4,'A composição dos planetesimais',650),(5,'A acreção de seixos foi',1100)],True)
add('silva','explicacao','Por que comparar outros sistemas planetários é útil para estudar a formação do Sistema Solar e por que os sistemas semelhantes observados não representam necessariamente todos os que existem?',
    'Não é possível criar sistemas planetários para testar hipóteses, e observações de sistemas de diferentes ambientes e idades ajudam a estudar sua formação e evolução. || A detecção é limitada pela tecnologia e por vieses observacionais; até o nosso sistema provavelmente revelaria apenas Júpiter se observado externamente com a tecnologia considerada.',[(8,'Analisar outros sistemas planetários',1500),(9,'Apesar dos vieses observacionais',1000)],True)
add('silva','explicacao','Como a interação entre um protoplaneta e o disco gasoso pode produzir migração orbital?',
    'Ao perturbar a densidade do disco, o protoplaneta recebe torque e pode ganhar energia e expandir sua órbita ou perder energia e reduzi-la.',[(6,'Ao perturbar a densidade',1000)])
add('silva','explicacao','Por que o crescimento rápido dos núcleos é importante para formar planetas gasosos?',
    'Os discos gasosos duram apenas alguns milhões de anos; os núcleos precisam crescer a tempo de acumular gás antes da dissipação.',[(5,'Nota-se que a acreção',1100)])
add('silva','aplicacao','Dois núcleos se formam em regiões frias do disco: um cresce rapidamente por acreção de seixos e outro cresce lentamente. Como a presença de gelo favorece o primeiro e qual diferença de envoltória gasosa pode resultar antes da dissipação do disco?',
    'O gelo torna os seixos maiores, tornando sua acreção eficiente. || O núcleo que cresce rápido pode acumular mais gás; o lento pode reter apenas uma fina camada antes da dissipação do disco.',[(5,'A acreção de seixos foi',1100),(6,'Os planetas gigantes gasosos',1200)],True)
add('silva','aplicacao','Uma equipe observa quedas periódicas no brilho de uma estrela; outra bloqueia a luz da estrela para tentar ver um planeta. Quais métodos correspondem a cada procedimento?',
    'As quedas de brilho correspondem ao trânsito planetário. || Bloquear a luz da estrela para observar o planeta corresponde à imagem direta.',[(8,'Trânsito Planetário:',500),(9,'Imagem Direta:',500)],True)
add('silva','aplicacao','Uma pesquisa quer complementar trânsitos na busca de planetas frios e de baixa massa, em separações de aproximadamente 0,5 a 10 UA. Qual técnica o artigo destaca para esse objetivo?',
    'Microlente gravitacional.',[(9,'Embora a maioria dos exoplanetas',1150)])

add('valio','factual','Como são chamadas as reversões bruscas e rápidas do campo magnético no vento solar observadas pela Parker Solar Probe?',
    'Switchbacks.',[(5,'Recentemente, em 2019',1150)])
add('valio','factual','O que são poros na descrição das manchas solares?',
    'Manchas solares pequenas ou jovens sem penumbra, constituídas apenas de uma umbra.',[(7,'As duas regiões juntas',700)])
add('valio','factual','Qual processo fornece a energia das explosões solares descritas no artigo?',
    'Reconexão magnética, em que as linhas do campo magnético se reconfiguram acima dos arcos coronais.',[(10,'A fonte de energia',650)])
add('valio','enumeracao','Quais são as quatro camadas da atmosfera solar separadas didaticamente no artigo?',
    'Fotosfera, cromosfera, região de transição e coroa.',[(2,'As camadas da atmosfera solar',650)])
add('valio','enumeracao','Quais dois gases estão associados às emissões verdes e às emissões azuis ou violetas das auroras, respectivamente?',
    'Oxigênio nas emissões verdes; nitrogênio nas azuis e violetas.',[(13,'A cor específica das auroras',1400)])
add('valio','enumeracao','Quais são as duas regiões principais de uma mancha solar?',
    'Umbra e penumbra.',[(7,'As manchas solares são compostas',600)])
add('valio','numerica','Quanto tempo a radiação de uma explosão solar leva para atingir a Terra, segundo o artigo?',
    'Oito minutos.',[(10,'A radiação emitida por uma explosão solar',450)])
add('valio','comparacao','Como a temperatura varia com a altitude na fotosfera e na cromosfera?',
    'Na fotosfera, a temperatura diminui com a altitude. || Na cromosfera, aumenta com a altitude.',[(2,'Com uma espessura',850),(3,'A temperatura da cromosfera',400)],True)
add('valio','comparacao','Como diferem o vento solar e uma explosão solar quanto ao que se propaga a partir do Sol?',
    'O vento solar consiste em partículas que escapam da gravidade solar e se propagam pelo espaço. || A explosão solar libera radiação eletromagnética e acelera partículas por reconexão magnética.',[(5,'O vento é gerado',550),(10,'A fonte de energia',950)],True)
add('valio','comparacao','Como diferem o campo magnético da umbra e o da penumbra quanto à intensidade e orientação?',
    'Na umbra, o campo é mais intenso, concentrado e vertical. || Na penumbra, é mais fraco, menos concentrado e mais inclinado.',[(7,'A umbra é a parte central',1500)])
add('valio','explicacao','Por que a umbra de uma mancha solar é mais fria e escura que a região ao redor?',
    'O campo magnético intenso e concentrado impede a convecção e o transporte de calor.',[(7,'A umbra é a parte central',1000)])
add('valio','explicacao','Por que a atividade solar pode diminuir a vida orbital de satélites baixos e também prejudicar a precisão do GPS?',
    'O aquecimento expande a termosfera, aumenta o arrasto e acelera o decaimento orbital dos satélites baixos. || Alterações da ionosfera afetam os sinais de GPS e podem causar atrasos e erros de posicionamento.',[(12,'Durante uma tempestade geomagnética',1700),(13,'A ionosfera também afeta',650)],True)
add('valio','explicacao','Por que o ciclo magnético global do Sol é de 22 anos, embora a atividade apresente um ciclo médio de 11 anos?',
    'O campo magnético reverte sua polaridade a cada 11 anos e precisa de 22 anos para retornar à polaridade original.',[(8,'Enquanto os fenômenos',700)])
add('valio','aplicacao','Após uma tempestade geomagnética, observam-se auroras em latitudes mais baixas e rápida perda de altitude de satélites baixos. Quais mecanismos descritos no artigo tornam esses dois efeitos compatíveis com o evento?',
    'Tempestades intensas aumentam a atividade auroral e permitem vê-la em latitudes mais baixas. || A expansão da termosfera eleva o arrasto atmosférico, provocando decaimento orbital mais rápido dos satélites.',[(13,'A intensidade das auroras',850),(12,'Durante uma tempestade geomagnética',1700)],True)
add('valio','aplicacao','Uma estrutura solar é vista primeiro além do limbo e depois, com a rotação, contra o disco do Sol. Como ela deve ser denominada em cada posição?',
    'Proeminência além do limbo; filamento contra o disco solar.',[(3,'As proeminências ou filamentos',1500)])
add('valio','aplicacao','Um instrumento registra fluxo solar de 700 km/s originado em buracos coronais polares. A qual regime de vento solar essa observação é compatível?',
    'Vento solar rápido, cujas velocidades típicas são de 600 a 800 km/s e cuja origem é associada a buracos coronais polares.',[(5,'Por outro lado, o vento solar rápido',950)])

def main():
    # As demais bases são acrescentadas nos arquivos de curadoria, mantendo uma fonte de verdade.
    for name in ('banco_alimentacao.py','banco_acessibilidade.py'):
        path=ROOT/name
        if path.exists():exec(compile(path.read_text(encoding='utf-8'),str(path),'exec'),globals())
    ids=[q['question_id'] for q in ITEMS]
    assert len(ids)==len(set(ids))
    path=ROOT/'perguntas-congeladas.jsonl'
    if path.exists():raise RuntimeError('Banco já congelado; não sobrescrever após coleta')
    path.write_text(''.join(json.dumps(q,ensure_ascii=False)+'\n' for q in ITEMS),encoding='utf-8')
    print('TOTAL',len(ITEMS),collections.Counter(q['corpus_id'] for q in ITEMS))
    for base in ('astronomia','alimentacao','acessibilidade'):
        group=[q for q in ITEMS if q['corpus_id']==base]
        print(base,collections.Counter(q['type'] for q in group),'multipassagem',sum(q['evidence_requirement']=='multipla' for q in group))
    print('SHA256',hashlib.sha256(path.read_bytes()).hexdigest())

if __name__=='__main__':main()

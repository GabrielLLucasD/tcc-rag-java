add('emag','factual','Como o eMAG organiza suas recomendações, em vez de dividi-las por níveis de prioridade?',
    'Por áreas ou seções de implementação.',[(17,'Para facilitar a implementação',1100)])
add('emag','factual','Qual deve ser o primeiro link da página, segundo a recomendação sobre âncoras?',
    'O link para ir ao conteúdo.',[(23,'Devem ser fornecidas âncoras',850)])
add('emag','factual','Qual recurso o eMAG indica para a disposição visual de elementos no lugar de tabelas de leiaute?',
    'Folhas de estilo, CSS.',[(25,'As tabelas devem ser utilizadas',500)])
add('emag','factual','Qual atributo fornece a descrição textual de uma imagem?',
    'O atributo alt.',[(46,'Deve ser fornecida uma descrição',500)])
add('emag','factual','Qual elemento HTML deve definir o título de uma tabela?',
    'CAPTION.',[(52,'O título da tabela',350)])
add('emag','factual','Qual formato o eMAG recomenda preferencialmente para disponibilizar documentos?',
    'HTML.',[(52,'Os documentos devem ser disponibilizados',650)])
add('emag','factual','Como o usuário deve ser informado sobre um erro de entrada detectado automaticamente?',
    'O item com erro deve ser identificado e descrito por texto.',[(76,'Quando um erro de entrada',600)])
add('emag','factual','Qual elemento HTML agrupa campos de formulário com informações relacionadas?',
    'FIELDSET.',[(79,'É recomendado que os campos',700)])
add('emag','factual','Qual alternativa de teclado é citada para a funcionalidade de arrastar e soltar?',
    'Os atalhos de recortar e colar.',[(38,'Deve-se garantir que scripts',800)])
add('emag','factual','Qual opção deve existir em tarefas com limite de tempo, quando esse limite não é absolutamente necessário?',
    'Desligar, ajustar ou prolongar o limite.',[(40,'Em uma página onde há limite',950)])

add('emag','enumeracao','Quais quatro divisões de informação são apresentadas como as mais comuns para um sítio?',
    'Topo, conteúdo, menu e rodapé.',[(28,'Áreas de informação',950)])
add('emag','enumeracao','Quais três formas de apresentar a explicação de uma sigla ou palavra incomum são previstas pelo eMAG?',
    'No próprio texto, em glossário ou por meio do elemento abbr.',[(58,'Recomenda-se que na primeira',950)])
add('emag','enumeracao','Quais três operações o usuário deve poder realizar sobre uma animação que inicia automaticamente?',
    'Pausar, parar ou ocultar.',[(69,'Para qualquer animação',450)])
add('emag','enumeracao','Cite quatro estratégias de segurança indicadas como alternativas ao CAPTCHA.',
    'Limites de conexão, monitoramento, consistência nas políticas de segurança e técnicas de desenvolvimento de serviços e formulários seguros.',[(81,'Recomenda-se uma combinação',950)])
add('emag','enumeracao','Quais dois atributos identificam o idioma principal em HTML e XHTML, respectivamente?',
    'lang em HTML; xml:lang em XHTML.',[(42,'Deve-se identificar o principal',700)])
add('emag','enumeracao','Quais três situações permitem o uso de caracteres pré-definidos em uma entrada de texto?',
    'Quando o texto é incluído após entrada do usuário. || Quando a semântica do documento justifica o preenchimento. || Quando os caracteres foram fornecidos previamente pelo usuário.',[(72,'A utilização de caracteres',1200)])
add('emag','enumeracao','Quais alternativas devem acompanhar um vídeo sem áudio e um arquivo de áudio gravado?',
    'Uma alternativa sonora ou textual para o vídeo sem áudio. || Uma transcrição descritiva para o áudio gravado.',[(64,'Deve haver uma alternativa',1050),(67,'Áudio gravado deve',900)],True)
add('emag','enumeracao','Em uma página com podcast e formulário, qual alternativa textual acompanha o podcast e quais atributos devem ligar o rótulo ao campo de entrada?',
    'Uma transcrição descritiva do áudio. || O atributo for do label e o id do input, com o mesmo valor.',[(67,'Áudio gravado deve',900),(71,'correspondentes no formulário',650)],True)

add('emag','numerica','Qual é a relação mínima de contraste entre fundo e primeiro plano recomendada pelo eMAG para a apresentação usual?',
    '4,5:1.',[(59,'A relação de contraste entre plano',850)])
add('emag','numerica','Qual é a relação mínima indicada para uma apresentação de alto contraste nos exemplos do eMAG?',
    '7:1.',[(59,'Contraste de 7:1',500)])
add('emag','numerica','Qual espessura mínima de borda é recomendada para destacar o foco do teclado?',
    'Dois pixels, ou 2 px.',[(63,'A área que recebe o foco',900)])
add('emag','numerica','Quantos níveis de cabeçalho são previstos conceitualmente na hierarquia HTML descrita pelo eMAG?',
    'Seis níveis, de H1 a H6.',[(20,'Os níveis de cabeçalho',1250)])

add('emag','comparacao','Como diferem as funções do título da página e da migalha de pão?',
    'O título representa o conteúdo principal da página. || A migalha de pão mostra a localização e o caminho hierárquico até a página atual.',[(43,'O título da página deve',1000),(44,'Deverá ser fornecido um mecanismo',1050)],True)
add('emag','comparacao','Como diferem as alternativas exigidas para vídeo com fala no idioma da página e para áudio gravado?',
    'O vídeo com fala deve ter legendas. || O áudio gravado deve ter transcrição descritiva.',[(64,'Deve haver uma alternativa',1050),(67,'Áudio gravado deve',900)],True)
add('emag','comparacao','Qual é a diferença entre associar um label a um campo e usar FIELDSET com LEGEND?',
    'A associação usa for e id iguais para vincular o rótulo ao campo. || FIELDSET agrupa campos relacionados, e LEGEND explica o propósito do grupo.',[(71,'correspondentes no formulário',650),(79,'É recomendado que os campos',950)],True)
add('emag','comparacao','Como diferem os controles de uma tarefa com prazo e de um slideshow que se move?',
    'O prazo deve poder ser desligado, ajustado ou prolongado, salvo quando absolutamente necessário. || O slideshow deve permitir parar e reiniciar o movimento, sendo desejável controlar sua velocidade.',[(40,'Em uma página onde há limite',950),(41,'Conteúdos como slideshows',1100)],True)
add('emag','comparacao','Como diferem a organização semântica geral do HTML e a utilização hierárquica dos cabeçalhos?',
    'A organização semântica usa cada elemento para sua finalidade e em ordem compreensível. || Os cabeçalhos organizam a importância e subordinação dos conteúdos e apoiam a navegação entre seções.',[(19,'O código HTML deve',1200),(20,'Os níveis de cabeçalho',1000)],True)
add('emag','comparacao','Qual é a diferença entre as pseudoclasses :focus e :hover?',
    ':focus define o estilo do elemento com foco do teclado; :hover define o estilo quando o mouse passa sobre o elemento.',[(64,'A pseudo-classe :focus',650)])
add('emag','comparacao','Como diferem as funções dos elementos TH e TD em tabelas simples?',
    'TH identifica cabeçalhos; TD identifica células de dados.',[(53,'Em tabelas de dados simples',850)])
add('emag','comparacao','Como difere a estrutura recomendada para o título de uma página interna e da página inicial?',
    'Na interna: assunto principal seguido do nome do sítio ou sistema. || Na inicial: apenas o nome do sítio ou sistema.',[(43,'O título é informado',850)])
add('emag','comparacao','Como deve diferir a implementação dos itens anteriores e do item atual em uma migalha de pão?',
    'As páginas anteriores devem ser links; a posição atual é a exceção.',[(44,'OBS: Na migalha de pão',500)])
add('emag','comparacao','O que distingue uma mudança de idioma que deve ser marcada de um nome próprio ou termo técnico compreendido no contexto?',
    'O conteúdo em idioma diferente deve ser identificado com lang. || A exigência não se aplica a nomes próprios ou termos técnicos compreendidos no contexto.',[(43,'Se algum elemento de uma página',750)])

add('emag','explicacao','Por que uma sequência lógica no código e um foco visualmente evidente são necessários para a navegação por teclado?',
    'A sequência do HTML determina a ordem de leitura e tabulação. || A marcação visual permite identificar o elemento que recebeu o foco do teclado.',[(22,'Deve-se criar o código HTML',1050),(63,'A área que recebe o foco',900)],True)
add('emag','explicacao','Por que o idioma principal deve ser declarado em cada página e como uma mudança de idioma no conteúdo deve ser tratada?',
    'Declarar o idioma auxilia a acessibilidade e a indexação por mecanismos de busca. || Elementos em idioma diferente do principal devem ser identificados com lang, ressalvadas as exceções previstas.',[(42,'Deve-se identificar o principal',700),(43,'Se algum elemento de uma página',750)],True)
add('emag','explicacao','Por que uma página acessível precisa tanto de HTML semântico quanto de texto de fácil compreensão?',
    'A semântica permite que leitores de tela identifiquem o tipo de elemento e seu conteúdo. || O texto deve ser compreensível sem exigir instrução superior ao ensino fundamental completo, ou ter informações suplementares ou versão simplificada.',[(19,'O código HTML deve',1500),(57,'O texto de um sítio',850)],True)
add('emag','explicacao','Por que a transcrição de um podcast e a audiodescrição de um vídeo atendem a necessidades diferentes?',
    'A transcrição oferece em texto o conteúdo sonoro, essencial para pessoas com deficiência auditiva e útil a quem não pode ouvir. || A audiodescrição torna audíveis informações visuais que não estão nos diálogos ou na faixa de áudio.',[(67,'Áudio gravado deve',1000),(68,'Vídeos que transmitem conteúdo visual',900)],True)
add('emag','explicacao','Por que os links adjacentes não devem ser separados apenas por espaços?',
    'Podem ficar confusos, especialmente para usuários de leitores de tela.',[(26,'Links adjacentes devem',950)])
add('emag','explicacao','Por que a hierarquia de cabeçalhos facilita a navegação com leitores de tela?',
    'Muitos leitores usam os cabeçalhos para navegar entre seções, pulando de um para outro.',[(20,'Os níveis de cabeçalho',1100)])
add('emag','explicacao','Por que o eMAG recomenda manter a mesma divisão de áreas nas páginas internas?',
    'Para o usuário se familiarizar mais rapidamente com a estrutura do sítio.',[(28,'Áreas de informação',1000)])
add('emag','explicacao','Por que efeitos visuais piscantes são desaconselhados, inclusive em publicidade de terceiros?',
    'Podem desencadear ataques em pessoas com epilepsia fotossensitiva.',[(40,'Não devem ser utilizados efeitos',650)])
add('emag','explicacao','Por que apenas oferecer um CAPTCHA em áudio não resolve integralmente o problema de acessibilidade?',
    'Algumas pessoas têm deficiência auditiva e visual, e o áudio não elimina a barreira para elas.',[(81,'Acessibilidade:',950)])
add('emag','explicacao','Por que a cor não deve ser o único meio de diferenciar um elemento ou transmitir informação?',
    'A informação ou distinção não pode depender exclusivamente de uma característica sensorial, como a cor.',[(59,'A cor ou outras características sensoriais',650)])

add('emag','aplicacao','Uma página em português contém um banner com texto e um parágrafo em alemão. Que tratamento deve ser dado ao banner e ao idioma do parágrafo?',
    'O banner deve ter descrição alternativa que reproduza seu texto. || O parágrafo em alemão deve ter o idioma identificado pelo atributo lang.',[(46,'Deve ser fornecida uma descrição',850),(43,'Se algum elemento de uma página',750)],True)
add('emag','aplicacao','Um formulário extenso agrupa dados pessoais e profissionais e detecta campos inválidos após o envio. Como devem ser marcados os grupos e apresentados os erros?',
    'Usar FIELDSET com LEGEND para explicar cada grupo. || Identificar o campo com erro e descrevê-lo por texto, permitindo localizar os campos afetados.',[(79,'É recomendado que os campos',950),(76,'Quando um erro de entrada',950)],True)
add('emag','aplicacao','Um portal tem slideshow automático e removeu a borda dos links ao receber foco. Que mudanças são necessárias para dar controle e orientação a quem usa teclado?',
    'Permitir parar e reiniciar o slideshow. || Manter o foco do teclado claramente visível, sem remover a borda de destaque.',[(41,'Conteúdos como slideshows',1100),(63,'A área que recebe o foco',900)],True)
add('emag','aplicacao','Um órgão publica somente um PDF com linguagem que exige leitura além do ensino fundamental completo. Que alternativas de formato e compreensão o eMAG prevê?',
    'Fornecer uma alternativa em HTML ou ODF. || Disponibilizar informações suplementares que expliquem ou ilustrem o conteúdo, ou uma versão simplificada.',[(52,'Os documentos devem ser disponibilizados',700),(57,'O texto de um sítio',850)],True)
add('emag','aplicacao','Um conjunto de links adjacentes está separado apenas por espaços. Qual organização o eMAG recomenda para tornar a separação mais clara?',
    'Uma lista em que cada item contenha um link, que pode ser estilizada com CSS.',[(26,'Links adjacentes devem',950)])
add('emag','aplicacao','Um seletor de cidade redireciona a página automaticamente ao mudar a seleção. Como o formulário deve confirmar a ação segundo o eMAG?',
    'A mudança deve ocorrer pelo acionamento de um botão, sem alteração automática que confunda o usuário.',[(71,'Quando um elemento de formulário',850)])
add('emag','aplicacao','Um desenvolvedor quer substituir CAPTCHA em um serviço público. Cite duas estratégias explicitamente recomendadas pelo eMAG.',
    'Limites de conexão e monitoramento.',[(81,'Recomenda-se uma combinação',950)])
add('emag','aplicacao','Um rótulo usa for="nome", mas o campo correspondente tem id="email". Como corrigir a associação prevista pelo eMAG?',
    'Usar o mesmo valor no atributo for do label e no id do campo correspondente.',[(71,'correspondentes no formulário',650)])

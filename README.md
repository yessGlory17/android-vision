# MINERVA — Spatial OS

[![Baixar APK Minerva](https://img.shields.io/badge/BAIXAR%20APK-MINERVA-167B9B?style=for-the-badge)](https://github.com/mattsykes3188-ui/cosmodex/releases/download/minerva-apk/Minerva.apk)

**[Download direto do APK](https://github.com/mattsykes3188-ui/cosmodex/releases/download/minerva-apk/Minerva.apk) · [Release Minerva](https://github.com/mattsykes3188-ui/cosmodex/releases/tag/minerva-apk) · [Compilações](https://github.com/mattsykes3188-ui/cosmodex/actions)**

Canal experimental de distribuição contínua. O GitHub publica o APK após compilar e passar nos testes automatizados da branch `minerva-vr`. A página da release identifica a versão, a revisão exata do código e a soma SHA-256. Se o primeiro build de publicação ainda estiver em andamento, o APK anterior está disponível [aqui](https://github.com/mattsykes3188-ui/cosmodex/actions/runs/52958289532/artifacts/18327241530).

## Instalação

1. Baixe `Minerva.apk` diretamente no celular Android 13+.
2. Instale o APK (autorize a instalação pela fonte utilizada, se solicitado).
3. Instale e inicie [Shizuku](https://play.google.com/store/apps/details?id=moe.shizuku.privileged.api) pela depuração sem fio. Autorize a Minerva.
4. Teste o desktop sem óculos e depois o modo VR, calibrando as lentes para seu headset.

O APK de teste usa assinatura de depuração. Sem uma chave persistente, o Android pode rejeitar uma atualização sobre a versão anterior. Desinstalar apaga as preferências e layouts locais; faça backup dos dados que precisar antes. A validação física no Galaxy S24 FE ainda está pendente.

## RC46 — V9.1 Android

A biblioteca V9.1 vem incorporada ao APK e o controlador Kotlin utiliza os 31 conjuntos de corpo inteiro/sentados; os quatro bustos não são desenhados no mundo. Rotina com cinco pontos, rotas alternativas, caminhada com verificação de obstáculos, repouso animado, sentar/levantar e seleção manual pelo menu Ctrl+Alt+I. As texturas de repouso e da sequência atual são mantidas no compositor. A troca de sequência decodifica atlas no GL thread; desempenho e conforto físico ainda não medidos. Piso de referência e oclusão aproximada da RC44 permanecem. Não há reconhecimento de mobiliário, envio de prompts ou leitura de conteúdo de apps. Se o manifesto não existir ou o repouso falhar, o código retorna ao sistema legado de sprites importados.

## Minerva V9.1 — Living Companion

A prévia espacial V9.1 e seus 35 atlas WebP foram versionados em `app/src/main/assets/minerva_v9`. Para gerar o HTML autônomo, execute `python3 tools/build_minerva_v91_preview.py`. Consulte [documentação V9.1](docs/minerva-v9.1.md). A prévia não substitui o compositor Android.

## Living Minerva RC45

Rotina opcional, ligada por padrão: depois de 18 segundos de repouso elegível, alterna caminhada, sentar no chão, alongamento e bocejo conforme as bibliotecas importadas. Entre ações, espera 24–36 segundos de repouso elegível. A pose sentada automática permanece por 12 segundos extras. Não inicia ações durante menus, launcher, arraste, foco/cinema ou nos quatro segundos após tecla/clique; animações em andamento pausam durante menus/gestos. Caminhada automática usa os dois pontos fixos do mundo e é evitada se a trajetória estimada cruzar o volume de um monitor; não é navegação por terreno nem colisão por pixel. Ctrl+Alt+I alterna a rotina ou escolhe poses manualmente; selecionar manualmente mantém repouso até reativar automático. Sem novas imagens ou permissões. Compatível com as duas pranchas RC43/RC44.

## Spatial Companion RC44

Minerva is a world-space upright sprite with independent XYZ position, a session-local estimated ground plane (1.60 m below initial eye), floor shadow and movement between two world positions. She does not follow head translation/rotation; recall explicitly relocates the anchor. Window/sprite painter ordering uses center distance; this native renderer has no per-pixel depth buffer, so crossing/intersecting planes are approximate. Virtual panorama is not a physical terrain mesh; mascot disabled in passthrough/focus/cinema. Import RC43 atlas and optional Minerva_RC44_Animacoes_Extras.png via separate picker. Five extra clips: walk, irritation, shyness, affection, floor sitting. Walk can mirror art, uses a fixed path with no navigation/collision solver. Menus pause animation but do not hide her. No voice/AI automation. Device validation pending.

## Animation Engine RC43

Importar Minerva_RC43_Animacoes.png (2560 × 2880, cinco linhas de oito quadros 320 × 576) na tela inicial Android. Ctrl+Alt+I > Animações reproduz sentar, comemorar, alongar, bocejar ou saudar, com pausa/retorno conforme o clipe. Saudação inicial automática; sem reações constantes. A animação pausa quando invisível. Uma sequência por vez permanece em texturas GL; a troca decodifica uma linha no compositor e pode causar breve atraso ainda não medido. Mantém compatibilidade com a prancha RC42. Sentar é pose livre, não ancorada à borda. A arte fica em importação local; não está no Git. Teste no aparelho pendente.

## Mascote RC42

Importe a prancha transparente Minerva_RC42_Poses.png (1024 × 832, quatro células de 256 × 832) na tela inicial Android. O arquivo fica localmente no armazenamento privado; a versão do Git não incorpora a arte binária. Ctrl+Alt+I ou busca Mascote Minerva abre as poses e permite ocultar ou trocar de lado. Quatro poses discretas da arte original, saudação inicial e ao trocar o foco; repouso automático ou pose manual. Renderizada atrás das janelas, sem área de clique; oculta em cinema, foco, menus e launcher. Sem animação contínua, voz nova ou agentes. A prévia HTML incorpora a arte. Teste físico pendente.

## Movimentação RC41

Arraste a pequena alça abaixo da barra de apps para mover o dock independentemente dos monitores; a posição é mantida durante a sessão. Ctrl+Alt+J ou buscar Trazer barra de aplicativos recupera a barra. Centralizar visão restaura a posição padrão. Janelas têm barra superior e alça inferior sempre disponível, inclusive inativas; arraste uma delas para mover. Grupo conectado continua se movendo junto. Em ambiente virtual, arraste individual preserva escala e orientação relativa; encaixe magnético conserva a escala. Sala mapeada mantém restrições de parede. Ctrl+Alt+L recupera a tela ativa; pelo menu contextual Trazer janela para cá é possível reposicionar individualmente. Sem mudanças no conteúdo dos aplicativos. Teste físico necessário.

## Adaptive UI RC40

Janelas estreitas usam barra compacta com Voltar, Cinema e Ajustes. As cinco ações de rotação/desktop, tamanho e distância continuam no submenu da janela. Janelas largas mantêm sete controles diretos. A escolha ocorre na reconstrução da janela por tamanho/orientação, não por movimento de cabeça ou cursor. Os alvos preservam o tamanho local, e a reserva de espaço do alinhamento considera a barra real, título e alça externa. Distância continua usando a escala espacial existente; a RC40 não altera automaticamente a escala óptica nem os pixels do aplicativo. Testar no headset.

## Spatial Typography RC39

Hierarquia de tamanhos e pesos para menus, nomes de apps, títulos de janelas, busca e central. Rótulos principais usam largura disponível descontando margem da textura e arredondamento; nomes longos recebem reticências sem invadir controles. Sombra do texto mais curta e discreta. Sem mudar fontes dos aplicativos, IPD, resolução, tamanhos de alvos ou posições. Legibilidade óptica depende de teste físico.

## Fluid Experience RC38

Abertura, minimização, restauração e foco usam opacidade independente da geometria (resposta exponencial baseada em tempo, com encerramento perto de zero/um). A entrada não desloca a janela em profundidade. Enquanto um clique de mouse comum está capturado, a interpolação da pose da janela fica suspensa; arraste e redimensionamento mantêm sua movimentação. Controles secundários e chegada da primeira imagem têm transições próprias. Minimização encerra entrada/hover pendentes; painéis totalmente ocultos saem da lista de desenho. Fechar continua liberando recursos imediatamente, sem animação que mantenha texturas destruídas. Reorganização do arco e restauração de espaços continuam com regras existentes. Validação física pendente.

## Visual Harmony RC37

Tratamento tonal leve do panorama virtual: Praia com saturação e realces suavizados; Cinema preserva tons escuros. Câmera real, conteúdo dos aplicativos e resolução não recebem esse tratamento. Vidro do shell com reflexos menos intensos e sombras de janelas discretas. Seletor de mundos em cartões inteiramente clicáveis com estado explícito. Luz ambiente existente permanece ajustável. Sem novos passes de renderização, texturas ou permissões; custo e conforto físico não medidos. A composição câmera + imersão mantém o shader anterior.

## Window Finish RC36

Barras superiores neutras com indicador estreito de estado (inativo, grupo, ativo, movimento e encaixe); área de arraste e ações de minimizar/fechar mantidas. Barra inferior agrupa navegação, tamanho e distância com separadores, só na tela ativa. Alça de redimensionamento fora do conteúdo, inclusive sua margem de hit-test, com contraste ao apontar. As dimensões e coordenadas dos apps não mudam. Reserva conservadora de espaço para o chrome no alinhamento e posicionamento. Sem novas funções ou permissões. Testar legibilidade e seleção no headset.

## Refined Launcher RC35

Launcher em grade fixa de 4 colunas e 3 linhas; cada cartão inteiro (ícone, nome e estado) recebe o clique. Favoritos e janelas abertas/minimizadas têm rótulos explícitos. Só a página atual é construída, sem deslizamento de alvos; navegação por páginas e filtros mantém a geometria. Busca abre a paleta existente, ChatGPT e Desktop continuam no cabeçalho. Desktop experimental aberto aparece no filtro Abertos. Nenhum app novo, nenhuma mudança na resolução ou ciclo de vida dos displays. A validação física continua necessária.

## Calm Control Center RC34

Central separada em Ajustes rápidos (seis ações em duas colunas, volume e três atalhos) e Estado do aparelho (seis leituras, desempenho e diagnóstico). Os botões têm posições fixas, a temperatura continua visível no rodapé e o HUD térmico permanece independente. Painéis do shell entram por opacidade sem deslocamento de profundidade; trocar aba do launcher não reinicia sua opacidade. Sem novos serviços ou permissões. As janelas de apps conservam sua animação existente. Validação óptica e física pendente.

## Refined Interaction RC33

Dock com alvos de clique de altura integral (ícone e rótulo), sem sobreposição. Ícones vetoriais próprios para busca, conversa, recentes, transferência e grupo. Botões sólidos usam mudança uniforme de cor ao apontar/pressionar, sem deslocar ou redimensionar alvos com mouse. Barras de monitores com contraste mais discreto e estados distintos para seleção, grupo, movimento e encaixe. Mantém as funções e limites da RC32. Teste físico ainda necessário.

## Comfort UI RC32

Menu rápido com mais espaço, texto maior e ícones nas ações principais. Paleta de superfícies neutras, destaque azul reservado à seleção; dock limitado a quatro apps (prioriza abertas, demais favoritos em Apps) e separação discreta entre apps e sistema. Controles inferiores e alça de redimensionamento aparecem somente no monitor ativo ou durante gesto capturado; a barra superior, minimizar e fechar continuam disponíveis em todas as telas. Hit testing exclui controles secundários ocultos. Nenhuma alteração de posição, resolução, grupo ou configurações salvas. A prévia é uma simulação de desktop, não uma reprodução óptica. Validar legibilidade, alvos e conforto no S24 FE.

## Spatial Clipboard RC31

Ctrl+Alt+B, busca ou ChatGPT > Produção e transferência abre uma biblioteca temporária de até cinco textos (16.384 unidades UTF-16 por texto). Copie no aplicativo de origem, importe explicitamente da área de transferência Android, escolha o texto e prepare para colar no monitor de destino. A Minerva solicita escrita via ClipboardManager em primeiro plano, marca conteúdo sensível para a prévia do Android e não injeta Ctrl+V nem envia prompts: clique no campo de destino e cole manualmente. Lista mostra somente tamanho, sem conteúdo. Limpeza e pausa removem as entradas da Minerva, mas não alteram automaticamente o clipboard Android. Acesso pode ser negado por foco, usuário/perfil ou política do sistema. Nenhuma leitura automática, permissão nova, rede, histórico persistido ou acesso privilegiado. Testar transferência real no S24 FE.

## Productivity Engine RC30

Menu rápido > ChatGPT agora reúne os três slots Pesquisa, Produção e Revisão, retomar, abrir outra tela e organizar em arco. Rotas usam o app oficial e navegadores instalados permitidos, deduplicados por pacote. Selecionar uma rota já aberta só restaura a janela, sem navegar novamente; abertura explícita de chatgpt.com na tela existente exige confirmação. DeX experimental é acessível no slot desktop já pronto, com navegador não utilizado por outra janela Minerva. Limite de 3 displays permanece; nenhuma janela é fechada para liberar vaga. Papéis são rótulos dos slots, não agentes, contas ou conversas verificadas. A abertura depende do Android e de Shizuku; um navegador pode reutilizar tarefas e exigir login. Não há automação de prompts, leitura de conversas, API ou garantia de sessões simultâneas independentes.

## Production Readiness RC29

Menus de lista aceitam setas para navegar, Enter para executar apenas a linha selecionada, seta esquerda para voltar quando disponível e Esc para fechar. O painel central continua orientado ao mouse. Abrir menu cancela gesto ativo e encerra hover/contexto do DeX. Hit testing verifica o estado lógico atual das telas mesmo quando a visibilidade muda entre eventos do mesmo frame. Diagnóstico de sessão (Sistema > Desempenho e RAM ou busca) mostra FPS/pico/escala do compositor, cancelamentos da fila, telas prontas para entrada e conexão Shizuku. Contagem inclui resets normais, não mede cliques perdidos nem latência ponta a ponta. Sem telemetria externa. Validação física ainda obrigatória.

## Spatial Desktop RC28 — candidata ao uso diário

Menu rápido de cinco ações: ChatGPT, Trazer janela para cá, Janelas e tarefas, Buscar comandos e Sistema e aplicativos. Janelas mostra os três slots, recentes e organização; organização agrupa foco, presets, recuperação e layout/espacos. Sistema reúne Central, apps, ajustes, lentes e desempenho. Submenus curtos têm retorno dedicado; menus longos conservam paginação. Dock e atalhos anteriores permanecem. Agrupar pelo menu usa a direção da cabeça, não mais o ponto original de clique; Trazer janela para cá conserva o ponto clicado. Não há mudanças em permissões, aplicativos, displays, renderização ou limites térmicos. RC28 é candidata, não uma declaração de estabilidade física.

## Estabilidade espacial RC27

Fila de mouse/teclado mantém o último estado físico dos botões mesmo quando a sobrecarga vem do teclado; após cancelamento, ignora movimentos com botão pressionado até soltura. Menus modais não permitem hit-test ou hover DeX por trás; dock não reconstrói botões durante clique. Cancelamento limpa gesto e hover, e atalhos consumidos mantêm a identidade até key-up, com reset em perda de foco. Cache de textos só descarta texturas não referenciadas por painéis vivos, inclusive ocultos. O limite de 400 é suave: texturas ainda usadas não são apagadas. Economia de aquisição em pressão térmica alta ou memória baixa continua ativa para monitores sem prioridade mesmo se economia normal estiver desligada. Não suspende apps ou altera resolução dos displays. Ganhos reais e estabilidade física ainda precisam de teste.

## Multitarefa espacial RC26

Ctrl+Alt+T ou Tarefas recentes no menu contextual/gerenciador lista os monitores abertos por uso recente; Ctrl+Alt+R alterna para o último monitor não minimizado. O histórico usa a identidade da janela, não o número reutilizável do monitor. Selecionar uma janela minimizada explicitamente restaura-a (o arco pode recalcular); alternar entre telas já visíveis preserva poses, escala e grupo. O foco do teclado é liberado no monitor anterior antes da troca. Histórico temporário somente das janelas abertas, sem títulos de documentos, conteúdo de conversas ou tarefas Android externas. Nenhum app é fechado automaticamente.

## Presets espaciais RC25

Ctrl+Alt+P, menu contextual ou gerenciador > Presets de trabalho: Programação cria uma estação plana a 2,6 m; Produção ChatGPT cria um arco de 30° a 2,5 m; Leitura isola o monitor ativo na posição atual; Entretenimento usa o cinema existente. Os presets trabalham somente com janelas abertas não minimizadas, mantêm a resolução de cada display e não escrevem preferências ou workspaces. Desfazer último preset restaura uma captura temporária da geometria, grupo e foco anteriores, desde que as mesmas janelas e estados minimizados continuem presentes. Se o cinema estava ativo antes do preset, o retorno é para a organização subjacente, não para o cinema. Não reabre apps nem muda notificações. Presets disponíveis nos ambientes virtuais sem mapeamento.

## Ergonomia espacial RC24

Gerenciador de monitores > Ergonomia do grupo (ou busca de comandos). Quatro opções de curvatura: plano 0°, leve 15°, curvo 30° e imersivo 45° entre telas adjacentes. A curva reorganiza os painéis ao redor do centro do conjunto e preserva suas escalas e resoluções. Altura move o grupo verticalmente em passos de 15 cm, com centro limitado aproximadamente a ±30°; inclinação gira cada painel em passos de 5° (até ±45°), sem alterar sua posição. Distância RC23 permanece. Workspaces preservam curvatura e inclinação com leitura compatível dos layouts antigos. Curvatura pode ser recusada se o grupo estiver perto demais. Reflow de monitores pode reajustar a geometria; calibração física e conforto precisam de teste no headset.

## Profundidade espacial RC23

No arco conectado, os botões de aproximar e afastar de qualquer janela movimentam o conjunto em passos de 0,30 m. Ctrl+Alt+PgUp/PgDn também funciona; no gerenciador, abra Distância do grupo. A transformação é uma translação comum na direção central do arco, preservando escala, orientação e distância entre telas. O limite de 1,15 a 6 m se refere à projeção dos centros sobre esse eixo (não à distância da borda à face). A organização salva preserva as poses. Reorganizar por abertura, fechamento ou redimensionamento recalcula o arco usando uma distância aproximada mantida na sessão; isso pode alterar o encaixe. Sem grupo, os controles individuais continuam existentes. Modo cinema e sala mapeada não usam o ajuste coletivo.

## Navegação espacial RC22

Quando o centro do monitor ativo fica fora da região frontal aproximada (±25° horizontal, ±18° vertical), surge um indicador de direção clicável. Ctrl+Alt+L traz o monitor ativo para frente; menu Localizar e trazer telas permite selecionar qualquer monitor. No arco, a recuperação aplica uma transformação comum ao conjunto visível, preservando dimensões e distâncias relativas. O modo foco continua ativo quando aplicável. Na sala mapeada, a recuperação individual respeita as paredes, e grupo não é recuperado automaticamente. O indicador não é uma medição exata do campo óptico; não reorganiza telas automaticamente. A seleção normal Ctrl+Alt+1/2/3 mantém o comportamento existente.

## Busca de comandos RC21

Ctrl+Alt+K, menu contextual > Buscar comandos ou Central > Comandos. Digite nomes de apps e funções em português, com ou sem acentos. Setas e Enter selecionam; Esc fecha, mouse e roda também funcionam. Busca local em lista de ações fixas, apps instalados e monitores existentes; texto não é interpretado como shell, URL ou prompt de IA. O texto de busca é temporário, até 64 caracteres, não vai para os apps e não é salvo. Atalhos abrem ChatGPT, central, foco, grupo, monitores, espaços, lentes, perfis e organização. Teclado físico necessário para digitar; sem IME ou voz nesta versão. Limites de displays, Shizuku e proteção térmica preservados.

## Central de controle RC20

Dock > Central, menu contextual > Central de controle ou Ctrl+Alt+C abre o painel sem fechar apps. Leituras atualizadas a cada segundo: temperatura da bateria, carga, estado térmico Android, RAM disponível/total, FPS do compositor e conexão do serviço Shizuku; rodapé indica mouse ativo e número de telas. Dados desconhecidos não são tratados como medições reais. Alterne Auto/Nitidez/Economia, orçamento adaptativo e encaixe, foco, grupo, volume e acesse espaços, janelas e lentes. Ações de organização podem fechar o painel. As leituras mudam apenas as texturas de texto, sem recriar áreas de clique. Nenhuma alteração de Wi-Fi, Bluetooth ou notificações Android. Proteções térmicas mantidas; modo Nitidez continua subordinado ao limite térmico.

## Focus Mode RC19

Dock > Foco, menu contextual > Concentrar no monitor ou Ctrl+Alt+D isola a tela selecionada sem alterar sua posição, tamanho, grupo ou minimizar as outras. O dock permanece acessível mesmo se desativado nas preferências; selecione outro monitor pelo dock ou Ctrl+Alt+1/2/3. Voltar no dock, o mesmo atalho ou Back/Home físico retorna à visão completa. O ambiente virtual escurece suavemente; câmera real não escurece por causa do foco. O modo cinema continua independente. Telas ocultas seguem a política adaptativa RC13 e continuam conectadas. O HUD térmico permanece. Ações explícitas de organização (reunir, trazer, arco, restaurar layout ou cinema) encerram o foco. Não altera notificações Android nem garante que apps continuem tarefas em segundo plano. Foco é temporário, não gravado no workspace.

## Grupo de monitores RC18

Menu contextual ou gerenciador > Unir e mover em grupo (Ctrl+Alt+A) cria o arco. Arraste a barra de qualquer tela para mover todas as visíveis juntas: rotação horizontal comum ao redor do ponto de visão inicial e deslocamento vertical comum, conservando distâncias entre monitores, tamanhos e escala. Soltar mantém o arco. Cancelar restaura as posições iniciais. Desagrupar conserva posições. O encaixe magnético individual não atua durante o arraste do grupo. Redimensionar uma tela continua reorganizando o arco; distância individual exige desagrupar. O grupo é salvo com o workspace RC15. Modo cinema e mapeamento de sala ficam fora da movimentação em grupo; janelas minimizadas reentram no arco ao restaurar. A movimentação vertical é limitada a ±30° do centro do arco. Abrir, fechar ou redimensionar uma tela pode recalcular o arco. Este comportamento substitui a separação automática ao arrastar da RC17.

## Spatial Intelligence RC17

Ao mover uma janela pela barra superior, as barras dos dois monitores ficam verdes quando um encaixe lateral próximo está disponível. Somente ao soltar a janela ela é alinhada; o vizinho permanece imóvel. O sistema considera largura, altura, distância, espaço para controles e outros monitores. Alinhamento de topo ou centro ocorre quando já estão próximos. O gerenciador permite desligar o encaixe. Novas janelas procuram espaço disponível sem reorganizar as existentes; ao fechar uma janela as demais conservam posição (exceto arco ativo). Trazer para cá mantém o ponto solicitado. Encaixe desativado no cinema e na sala mapeada; no arco, mover uma janela manualmente separa o grupo como antes. As projeções angulares são aproximações, e não uma garantia de ausência de colisões físicas em todas as orientações. 

## Spatial UX RC16

Dock mais próximo da visão, monitores em ordem numérica, rótulos de aplicativos, atalhos acima do dock e acesso direto ao arco. Menus contextuais com até cinco ações por página, navegação por setas ou roda, fechamento explícito e sem click-through. Superfícies sólidas substituem vidro em partes do shell para reduzir amostragem de ambiente. Feedback do mouse não desloca ou amplia ícones; barras de janelas mantêm o foco destacado. Todos os recursos RC15 permanecem, sem novas permissões. A aparência e o campo de visão dependem das lentes e requerem teste físico.

## Espaços persistentes RC15

Espaços > Trabalho, Pessoal ou Produção permite salvar e restaurar até três monitores, com número, tamanho, escala, posição e orientação relativas ao launcher, estado minimizado, foco e modo arco. Confirmação antes de substituir um layout. Layouts RC12 e anteriores são migrados na leitura, sem apagar os dados antigos. DeX experimental pode ser salvo e reaberto se o Android for compatível; não restaura suas tarefas internas. Atalhos web preservam apenas a intenção de abrir chatgpt.com em navegador compatível quando a janela não está aberta. Nenhuma conversa, URL de aba, senha ou credencial é gravada. Janelas adicionais permanecem abertas; slots são ajustados sem colisão e o arco só é retomado automaticamente quando o conjunto corresponde ao salvo e não há mapeamento de sala. A ROM pode recusar a abertura de apps. 

## Conforto visual RC14

Lentes > Geometria mantém os ajustes de IPD, distância e distorção. Lentes > Leitura (também acessível pelo menu contextual) oferece amostras de texto em tamanhos diferentes e três filtros: Auto (uma amostra quando escala <=100%, quatro acima), Leitura (prioriza amostra central acima de 100%) e Suave (quatro amostras). Todas as amostras finais são confinadas ao olho correto. Brilho visual 65–100% e tom quente 0–20% modificam apenas a composição estereoscópica, não o brilho físico nem as configurações do sistema. Restaurar visual não altera calibração óptica. Não é teste clínico, não aumenta a resolução física e não garante conforto. Faça pausas e retire o headset se houver desconforto. As metas térmicas RC13 permanecem.

## Desempenho por monitor RC13

Economia por monitor (padrão no S24 FE) limita a frequência de aquisição de novas texturas dos monitores secundários: intervalos de 33/50/67 ms conforme calor e pressão de RAM; janelas escondidas 67/100 ms. Monitor ativo, sob cursor ou em interação e cinema não têm esse limite. Todos os displays continuam conectados e a textura pendente continua sendo consumida periodicamente. Isso não limita o FPS interno do app, nem comprova redução de RAM ou temperatura. Dock > Janelas > Desempenho e RAM mostra memória disponível do sistema (ActivityManager), atualizações de textura por segundo e estimativa de três buffers RGBA por display, não memória do aplicativo. Atualize para consultar as leituras. O HUD térmico indica baixa memória. Nenhum encerramento automático novo por pressão de memória; proteção térmica e detecção de display sem conteúdo permanecem.

## Gerenciador de monitores RC12

Dock > Janelas ou menu contextual > Gerenciar monitores mostra os três slots numerados, incluindo minimizados. O foco fica destacado na barra superior e no dock. Ctrl+Alt+1/2/3 seleciona monitor, Ctrl+Alt+M abre gerenciador, Ctrl+Alt+A alterna arco, Ctrl+Alt+G reúne, Ctrl+Alt+H abre/fecha launcher e Ctrl+Alt+F alterna cinema. Cliques e teclas entram na mesma fila por frame; tecla solta volta ao display original e teclas presas são liberadas ao perder foco. O arco preserva ordem dos slots ao alternar foco. Sem aumentar o limite de três displays.

## Mouse responsivo RC11

Eventos do mouse são processados no mesmo frame da pose e geometria das janelas. Movimentos absolutos sem botões são agrupados, preservando o primeiro e último ponto de cada sequência; arrastes, scroll e bordas de botões mantêm sua ordem. Fila limitada a 256 eventos: em sobrecarga extrema cancela o gesto, sem inventar cliques. Perda de foco ou dispositivo limpa eventos pendentes. Controles não encolhem ao clicar com mouse. O objetivo é reduzir atrasos e evitar cliques com geometria de outro frame; desempenho físico ainda não medido.

## Precisão do mouse RC10

Eventos de botão não modificam a posição após inicialização do cursor. Um clique fixa seu ponto espacial até movimento físico intencional (5 pixels de entrada Android); arraste recebe apenas movimentos reais, sem eventos artificiais por frame. A soltura preserva o alvo do clique, e a troca de captura relativa/absoluta reancora a origem. A posição em modo mono usa a projeção correspondente ao campo de visão. Sem suavização de movimento em hover. Clique esquerdo mantém seleção; direito e meio mantêm as opções da RC9. Requer validação física do mouse e headset.

## Produtividade RC9

Botão direito fora do conteúdo DeX ou botão do meio abre opções espaciais: trazer janela ao ponto clicado, unir/separar em arco, ChatGPT, aplicativos e ajustes. O arco reúne as telas em painéis planos contíguos, não altera resolução e reordena ao redimensionar. Arrastar manualmente ou trazer uma janela desativa o agrupamento. ChatGPT abre o app instalado ou o site oficial em navegadores existentes; use navegadores distintos para tentar até três displays independentes, ou abas dentro do navegador no DeX. A ROM/navegador pode reutilizar tarefas, não há promessa de múltiplas instâncias nem automação. Login é diretamente no navegador. O HUD mostra temperatura da bateria, carga e estado térmico do Android, inclusive no cinema. Não é leitura de temperatura do chip. Os limites térmicos existentes são mantidos; a gravação pausa em HOT.

## Perfil Galaxy S24 FE (RC8)

Detectado automaticamente em modelos Samsung SM-S721. Em Controle e interação, use **Aplicar configuração S24 FE** para configurar Auto, diagnóstico, desligar mapeamento ARCore e gravação. Não modifica IPD, lentes, layouts ou a preferência de mãos. O perfil pode ser desativado. Com mouse conectado, processamento de mãos é suspenso e volta quando desconectado, se habilitado. A câmera de passthrough continua disponível. Renderização visa 60 Hz; escala Auto 70–100%, Nitidez 70–115%, Economia 70–85%, com limites térmicos. São metas e parâmetros, não medições físicas. O DeX mantém seu display 1920×1080. 

## Redimensionar janelas

Arraste o botão azul com setas diagonais no canto inferior direito. O canto superior esquerdo fica fixo; janelas comuns mudam largura e altura, e o monitor DeX mantém a proporção 16:9 sem alterar a resolução interna. Arraste a barra superior para mover a tela. A janela não recebe cliques de aplicativos durante o redimensionamento.

## DeX Bridge experimental

Em Apps > DeX Lab > Criar monitor, a Minerva tenta abrir um monitor virtual de 1920×1080/284 dpi com decorações do sistema. Requer Android 16+, Shizuku e suporte da ROM. Não força serviços Samsung nem altera configurações globais. Um frame recebido não prova que o DeX iniciou. O painel mostra ID, frames e pacotes detectados; use Atualizar para consultar. O display permanece aberto até encerramento explícito, mesmo sem tarefas. O usuário pode voltar às janelas comuns pelo menu. Consulte [notas RC5](docs/minerva-1.0-rc5.md).

## Recuperação sem mouse

No VR sem mouse conectado, se as mãos ficarem indisponíveis, o painel de emergência permanece acessível. Com mouse conectado, ele não aparece. Fixe o olhar em um botão por 1,8 s. Use **Olhar** para habilitar seleção geral ou **Mãos** para tentar recuperar o detector. Em Ajustes, **Simular perda da mão (15 s)** ignora temporariamente os dados das mãos para testar a recuperação. Não é necessário retirar o celular para esse teste. Se o renderizador inteiro travar, a recuperação interna pode não responder.

## Recursos

- Desktop espacial com até três janelas Android compatíveis, launcher, dock, favoritos, minimizar, restaurar, mover e redimensionar.
- Dois cenários panorâmicos procedurais: Praia e Cinema. Câmera opcional separada.
- Controle por olhar, botão, mouse Bluetooth com cursor espacial, controle Bluetooth e rastreamento experimental das mãos. Mouse conectado tem prioridade; clique do meio abre o menu, direito abre contexto dentro do desktop experimental.
- Layouts Trabalho e Pessoal, calibração óptica e resolução estereoscópica adaptativa.
- Diagnóstico de FPS e proteção térmica. Não há garantia de desempenho ou compatibilidade de todos os aplicativos.

## Desenvolvimento

`git clone -b minerva-vr https://github.com/mattsykes3188-ui/cosmodex.git Minerva`

`./gradlew :app:assembleDebug :app:testDebugUnitTest`

O workflow em `.github/workflows/cosmodex-android.yml` mantém o APK de testes na release `minerva-apk`, sem adicionar binários grandes ao histórico Git. A tag é um canal contínuo, não um snapshot de cada build; a revisão exata consta nas notas da release. A publicação é exclusiva da branch Minerva e não modifica a linha vestível.

Para permitir atualizações instaláveis com a mesma assinatura, configure uma chave de depuração dedicada no segredo GitHub Actions `MINERVA_DEBUG_KEYSTORE_BASE64` (formato base64, alias androiddebugkey, senhas padrão android). Não envie arquivos de chave ao Git. Para distribuição de produção, use uma chave de release própria.

## Privacidade e limitações

Frames da câmera são processados localmente; gravação de sessão é opcional. O assistente opcional requer configuração explícita e envia somente perguntas solicitadas ao servidor configurado. Conteúdos protegidos podem aparecer pretos. Não use a câmera do VR como auxílio de navegação ou segurança. Interrompa o uso se sentir desconforto ou se o celular aquecer.

## Origem e licença

Minerva é uma derivação do projeto [Android Vision](https://github.com/yessGlory17/android-vision), utilizando ARCore, MediaPipe, Shizuku e OpenGL ES. O código continua sob [GPL-3.0](LICENSE). Consulte a documentação original em [docs/upstream-vision-readme.md](docs/upstream-vision-readme.md) para atribuições, tecnologias e gestos da base (algumas informações históricas não correspondem à versão Minerva).

[Guia de validação física](docs/minerva-1.0-rc1.md) · [Notas RC2](docs/minerva-1.0-rc2.md)

# Alice Editor

Editor de falas dos jogos da AliceSoft (.ain, System 4) para Android. Versão 1.0.4.

## Tipos de arquivo

- **JSON**: cada valor de texto vira uma fala editável (as chaves não); ao salvar, só os textos traduzidos são trocados e o resto do arquivo fica igual
- **.ain** da AliceSoft (abaixo)

## Formatos de .ain aceitos

- System 4 comprimido (AI2), sem compressão (VERS) e **criptografado** (jogos mais antigos, como Sengoku Rance)
- Falas na seção MSG0 (versões até 6) ou MSG1 (jogos novos, como Rance IX/X)
- System 3.9 (AINI): só as mensagens da seção MSGI
- O texto das versões ainda mais antigas (System 1 a 3) fica nos arquivos de cenário (.ALD), não no .ain

## Recursos

- Abrir o .ain, buscar, editar fala por fala e salvar o .ain novo (botões de abrir e salvar na barra do topo)
- Salvar direto na pasta do jogo (escolhe a pasta uma vez; guarda cópia .bak do arquivo original)
- Opções rápidas acima da busca: limite de caracteres, só não traduzidas, remover acentos e "ç", falas vazias
- Importar/exportar CSV (colunas: ID, Original, Tradução; o ID é o número da fala, começando em 0)
- Limite de caracteres por jogo (e por fala); avisa quando a tradução passa do limite
- Problemas e reajuste: lista o que pode dar erro no jogo e redistribui as palavras nas mesmas linhas do trecho
- Falas repetidas, localizar e substituir, e tradução automática (Google Tradutor, online), cada uma na sua tela
- Textos do sistema: vê e edita todos os textos do .ain (menus, escolhas, mensagens), não só as falas de diálogo
- Tradução automática entre qualquer par de idiomas do Google Tradutor, também na janela de edição de cada fala
- Glossário por jogo: a tradução automática usa sempre a sua forma para nomes, golpes e itens, e dá para conferir onde a tradução não seguiu
- Backup e restauração do projeto (completo, com o .ain, ou só as traduções)
- Marcar falas para revisar (⚑), rascunhos automáticos e tela de progresso por trecho do jogo
- Um projeto por jogo: as traduções de cada .ain ficam separadas
- Modo ao vivo: botão flutuante sobre o jogo; lê a tela com PaddleOCR (modelos de ~12 MB baixados uma vez, depois funciona offline), acha a fala no .ain e abre a edição na cena certa
- Tema claro/escuro automático

## Compilar

O APK é gerado pelo GitHub Actions (aba Actions > Build > Artifacts). O app é assinado com a chave fixa
`app/alice-release.jks`, então cada versão nova instala por cima da anterior sem perder dados.

## Créditos

- PaddleOCR (modelos PP-OCRv5, Apache-2.0): https://github.com/PaddlePaddle/PaddleOCR
- ONNX Runtime (MIT): https://onnxruntime.ai

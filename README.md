# CompilaTudo Android + Câmera AI Pro Studio

Este repositório contém dois aplicativos Android independentes:
- **CompilaTudo**: importa e analisa projetos Android e outros projetos.
- **Câmera AI Pro Studio**: aplicativo de câmera e criação de conteúdo para Android, com foco em compatibilidade com o Motorola Moto G24.

## Câmera AI Pro Studio — recursos já implementados no código
- Captura de fotos usando CameraX com prioridade para qualidade.
- Gravação de vídeo com áudio pela câmera.
- Seleção automática da maior qualidade de vídeo suportada pelo dispositivo, com fallback.
- Alternância entre câmera frontal e traseira.
- Gravação de áudio AAC 48 kHz / 192 kbps pelo microfone, salva em Música/Camera AI Pro.
- Gravação de tela usando MediaProjection e serviço em primeiro plano.
- Gravação de tela enquanto a prévia da câmera permanece aberta, permitindo capturar a tela e a imagem da câmera na mesma gravação.
- Salvamento de fotos, vídeos de câmera, gravações de tela e áudios na biblioteca de mídia Android.
- Editor interno inicial para selecionar um vídeo, definir início/fim em segundos e exportar um trecho sem recodificação quando o contêiner e os codecs permitirem.

## Recursos planejados, ainda não implementados
- Auto-Tune real com detecção de pitch e correção por escala.
- Processamento vocal em tempo real, reverb, compressor e equalizador.
- Editor avançado com timeline multipista, transições, legendas, filtros, edição de áudio e exportação configurável.
- Embelezamento facial e aprimoramento por IA.
- Biblioteca interna de projetos e gravações.

Esses recursos planejados não devem ser considerados disponíveis até que sejam implementados e testados.

## Compilação na nuvem
O GitHub Actions compila os APKs debug dos módulos `:app` e `:camera`. Abra a aba **Actions**, selecione a execução mais recente e baixe o artefato **Camera-AI-Pro-APK**.

## Limites e permissões
- O app não substitui à força o aplicativo de câmera do sistema; pode ser escolhido como câmera padrão apenas onde o Android oferecer essa opção.
- Resolução e FPS dependem dos modos realmente expostos pelo hardware e pelo driver Motorola.
- Gravação de tela exige consentimento explícito do usuário do Android em cada sessão.
- A gravação de tela com prévia de câmera captura o que aparece no ecrã; não é composição profissional de duas fontes de vídeo independentes.
- O Moto G24 pode limitar resolução, taxa de quadros e processamento simultâneo por memória, temperatura e capacidades do chipset.

## Segurança
A câmera, o microfone e a captura de tela só são iniciados por ações explícitas do usuário. O serviço de gravação de tela usa notificação persistente do Android.

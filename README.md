# CAMERA AI PRO STUDIO

Aplicativo Android de captura e criação de conteúdo, em desenvolvimento para Android 14 e aparelhos como o Motorola Moto G24.

Este repositório contém dois aplicativos independentes:
- **camera**: CAMERA AI PRO STUDIO.
- **app**: CompilaTudo, ferramenta separada de importação e análise de projetos ZIP.

## Recursos presentes no código do módulo camera
- Pré-visualização com CameraX.
- Alternância entre câmera traseira e frontal.
- Captura de fotos JPEG com prioridade à qualidade.
- Gravação de vídeo com áudio AAC quando permitido pelo dispositivo.
- Gravação de áudio M4A/AAC.
- Captura de tela por MediaProjection, com gravação MP4/H.264.
- Editor inicial para corte de vídeo sem recodificação quando o formato permite.

## Recursos ainda não concluídos
- Autotune real com detecção de pitch, correção por escala e processamento vocal em tempo real.
- Reverb, compressor, equalizador e monitoramento vocal.
- Embelezamento facial por IA.
- Editor multipista de vídeo e áudio, filtros, transições, legendas e exportação avançada.
- Câmera flutuante/overlay sobre outros aplicativos.
- Composição profissional de câmera e captura de tela como duas fontes independentes, com áudio sincronizado.
- Testes instrumentados em aparelhos físicos, incluindo Moto G24.
- Assinatura de release, política de privacidade, ficha da loja e publicação.

Não considere recursos pendentes como disponíveis no aplicativo.

## Limites técnicos
- O app complementa a câmera nativa; não a substitui à força.
- Resolução e FPS dependem dos modos expostos pelo hardware e pelo driver Motorola.
- A captura de tela exige consentimento explícito do Android em cada sessão.
- A gravação de tela captura o que está visível no ecrã, incluindo a prévia da câmera quando ela permanece aberta. Não é composição de duas fontes de vídeo independentes.
- O Moto G24 pode limitar resolução, FPS e processamento simultâneo por memória, temperatura e chipset.

## Compilação
Requisitos: JDK 17, Gradle 8.9, Android SDK Platform 35 e Build Tools 35.0.0.

```bash
gradle --no-daemon :camera:assembleDebug
gradle --no-daemon :app:assembleDebug
```

O workflow em `.github/workflows/android.yml` compila os APKs debug e publica os artefatos **Camera-AI-Pro-APK** e **CompilaTudo-debug-apk** na execução do GitHub Actions.

Caminhos esperados:
- `camera/build/outputs/apk/debug/camera-debug.apk`
- `app/build/outputs/apk/debug/app-debug.apk`

## Critérios para lançamento
O APK debug não é versão de produção. Antes de lançamento público, é necessário:
1. Concluir e testar as funcionalidades anunciadas.
2. Corrigir falhas de compilação e executar testes funcionais em hardware real.
3. Revisar permissões, privacidade, retenção e exclusão de arquivos.
4. Preparar ícone, identidade, acessibilidade e compatibilidade de telas.
5. Configurar chave de assinatura segura e gerar APK/AAB release assinado.
6. Preparar política de privacidade, classificação etária, ficha da loja e materiais de suporte.
7. Publicar e monitorar falhas e avaliações.

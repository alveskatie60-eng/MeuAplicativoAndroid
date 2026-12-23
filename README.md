# CompilaTudo

Aplicativo Android para importar, identificar e preparar projetos de software para compilação, com foco em uso pelo próprio celular.

## Estado atual

**Versão em desenvolvimento: 0.1.0**

O módulo `app` contém uma primeira implementação funcional de:

- Seleção de projetos no armazenamento acessível pelo Android.
- Importação e extração de arquivos ZIP.
- Proteção contra caminhos maliciosos no conteúdo do ZIP (zip-slip).
- Limites de segurança para quantidade de entradas e volume extraído.
- Identificação inicial de linguagens, motores e manifestos de build.\n- Classificação inicial de projetos Android nativos, Flutter e React Native/Expo provável.\n- Recomendações de toolchain sem executar scripts importados.\n- Geração e compartilhamento de relatório técnico pelo menu de compartilhamento do Android.
- Exibição da pasta privada onde o projeto foi importado.
- Análise sem executar scripts ou código do projeto importado.

## O que ainda não está implementado

Esta versão **não compila automaticamente o projeto ZIP importado**. Também não oferece ainda:

- Extração de arquivos RAR.
- Resolução automática de dependências e instalação dinâmica de toolchains.
- Compilação de projetos Android, Flutter, React Native, jogos ou projetos nativos arbitrários.
- Execução isolada de código importado.
- Envio automático de projetos para um serviço de compilação na nuvem.
- Download e instalação do APK gerado a partir do próprio aplicativo.
- Edição integrada de código, terminal ou depuração.

A identificação de um manifesto (por exemplo, `build.gradle`) não significa que o projeto já esteja pronto para compilar. A análise é heurística: a classificação de React Native/Expo é indicativa e precisa ser confirmada pelo conteúdo e scripts do projeto.

## Compilação do próprio CompilaTudo

O repositório contém um workflow do GitHub Actions em `.github/workflows/android.yml`. Ele compila somente o módulo `:app`, usando:

- JDK 17
- Gradle 8.9
- Android SDK Platform 35
- Android Build Tools 35.0.0

A compilação pode ser iniciada por um push que altere arquivos relevantes ou manualmente pela aba **Actions** do GitHub.

Quando a execução terminar com sucesso, o APK de depuração ficará disponível no artefato:

`CompilaTudo-debug-apk`

O artefato é temporário e tem retenção configurada de 14 dias. APK debug é destinado a testes; não é uma versão assinada para distribuição pública.

## Arquitetura planejada

A evolução do produto deve separar responsabilidades:

1. **Aplicativo Android:** importação, gerenciamento, inspeção e preparação dos projetos.
2. **Orquestrador de builds:** envio controlado do projeto e acompanhamento do estado da compilação.
3. **Executor em nuvem:** ambiente isolado com SDKs e toolchains compatíveis com o projeto.
4. **Diagnóstico:** coleta de logs, classificação de falhas e orientação para correção.
5. **Central de artefatos:** disponibilização segura de APKs/AABs e histórico de builds.

Não se deve colocar tokens permanentes de GitHub ou credenciais de serviço dentro do APK. A integração com builds na nuvem precisa de autenticação e gerenciamento seguro de credenciais.

## Critérios para lançamento

Antes de uma versão pública, ainda será necessário:

1. Implementar e testar a compilação de projetos importados em executor isolado.
2. Criar integração segura entre o aplicativo e o serviço de builds.
3. Testar importação, cancelamento, falhas, projetos grandes e recuperação de estado.
4. Validar instalação e funcionamento em aparelhos reais, incluindo o Moto G24.
5. Revisar permissões, armazenamento, privacidade e tratamento de arquivos.
6. Configurar assinatura de release e gerar APK/AAB de produção.
7. Preparar política de privacidade, acessibilidade, compatibilidade e materiais de publicação.

## Estrutura do repositório

- `app/`: aplicativo CompilaTudo.
- `camera/`: módulo separado, fora do pipeline de compilação do CompilaTudo.

O módulo `camera` não faz parte do escopo funcional do CompilaTudo.


## Editor automático do módulo camera

O módulo `camera` agora possui uma primeira função de seleção automática de trecho:

- Analisa quadros reduzidos localmente no aparelho.
- Calcula uma métrica simples de diferença visual entre quadros consecutivos.
- Sugere uma janela de até 12 segundos com maior movimento visual.
- Preenche os tempos de início e fim para revisão antes da exportação.

**Limitações:** essa seleção é uma heurística de movimento, não reconhecimento semântico de ações ou compreensão por IA. Não cria ainda uma montagem de vários vídeos, não sincroniza música e não aplica correção de cor ou estabilização. O comportamento precisa ser compilado e validado em aparelho real antes de ser considerado funcional em produção.


## Serviço de compilação na nuvem (MVP técnico)

Foi adicionado o diretório `build-service/` com uma primeira implementação de API para receber projetos ZIP, validar caminhos e limites, executar projetos Android Gradle com Gradle Wrapper em containers descartáveis e disponibilizar APK debug. Consulte `build-service/README.md` para arquitetura, configuração e limites.

**Importante:** o serviço é código-fonte, ainda não está hospedado nem conectado ao aplicativo. O MVP suporta apenas Android Gradle com `gradlew`; não compila ainda Flutter, React Native, iOS ou projetos arbitrários. O serviço exige servidor Linux dedicado com Docker e configuração segura. Não publique a API diretamente na internet nem inclua a chave de serviço no APK. O executor ainda precisa de hardening e revisão de segurança antes de aceitar projetos de terceiros em produção.

# CompilaTudo Build Service — MVP técnico

Este serviço é um primeiro executor remoto para projetos **Android Gradle** que contenham `gradlew`. Recebe ZIP, valida caminhos e tamanho, cria um job, executa o build em container descartável e disponibiliza o APK debug.

## Limites atuais

- ZIP até 100 MB; extração até 300 MB e 10.000 entradas.
- Android Gradle com Gradle Wrapper, na raiz do ZIP ou dentro de uma única pasta de projeto.
- Gera APK de depuração (`assembleDebug`), não AAB nem release assinada.
- Fila local limitada a dois jobs (um executando e um aguardando); somente um worker compila por vez.
- Sem fila distribuída, autenticação por usuário, cobrança, retenção automática ou integração no app Android.
- O container de build tem limites de memória/CPU/processos, filesystem somente leitura fora do workspace/tmpfs e remove capabilities. A rede é habilitada para baixar dependências Gradle; isso ainda exige política de egress/isolamento adicional antes de produção.
- Jobs em andamento são marcados como interrompidos após reinicialização do serviço; containers órfãos identificados pelo rótulo do produto são removidos.
- O serviço monta o socket Docker do host. Portanto, o serviço API é componente de alta confiança e **não deve ser exposto diretamente à internet**. Use-o apenas em servidor dedicado, atrás de proxy TLS/firewall, com chave forte e controle de acesso.
- Este MVP não é adequado para multi-tenant nem para projetos não confiáveis em produção sem hardening, isolamento por VM/microVM, quotas, logs estruturados e revisão de segurança independente.

## Construir e executar

No servidor Linux dedicado com Docker instalado:

```sh
cd build-service
docker build -t compilatudo-android-builder:0.1 ./builder
cp .env.example .env
# Substitua a chave de exemplo por um segredo aleatório forte.
set -a; . ./.env; set +a
docker compose up --build -d
```

A API fica vinculada a `127.0.0.1:8080` por padrão. Para acesso externo, configure um proxy reverso TLS com autenticação e firewall; não exponha a porta diretamente. O endpoint de saúde é `GET /health`. Para criar um build, envie um ZIP:

```sh
curl -H "Authorization: Bearer $COMPILATUDO_API_KEY" \
  -F "file=@projeto.zip" http://127.0.0.1:8080/v1/builds
```

Consulte `GET /v1/builds/{id}` até `status=succeeded`; baixe por `GET /v1/builds/{id}/artifact`.

**Não coloque a chave de API no APK.** A integração móvel deverá usar autenticação individual e tokens de curta duração emitidos por um backend de identidade.

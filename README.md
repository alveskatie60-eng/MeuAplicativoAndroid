# CompilaTudo Android

Aplicativo Android para importar projetos compactados, identificar linguagens e arquivos de build e orientar a compilação.

## MVP inicial
- Selecionar arquivos ZIP pelo seletor seguro do Android (SAF).
- Extrair o conteúdo para a área privada do app, com validação contra Zip Slip.
- Identificar linguagens e manifests de build comuns (Gradle, Maven, npm, Python, C/C++, Rust, Go etc.).
- Exibir inventário e diagnóstico inicial.

## Limitações declaradas
RAR será identificado, mas a extração será habilitada em uma etapa posterior com biblioteca apropriada. Identificar linguagens não significa compilar qualquer projeto. Cada stack exige toolchain, SDK, dependências e recursos compatíveis. Builds Android completos poderão usar runner remoto.

## Segurança
Projetos importados são código não confiável. O app não executa scripts automaticamente. A primeira versão apenas importa e analisa arquivos.

## Compilação remota
O workflow usa GitHub Actions para compilar sem computador local. Em caso de indisponibilidade temporária do Maven Central, o processo utiliza um espelho Maven e tenta novamente até três vezes.

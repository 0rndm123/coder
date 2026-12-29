# Code Reader Android — protótipo nativo (2026-10-19)

Módulo Android independente dentro do repositório `0rndm123/coder`. A versão web/PC na raiz mantém-se funcional.

## Compatibilidade e arquitetura

- Android **6.0 (API 23) ou superior**; fabricante não específico. Inclui aparelhos Samsung, Xiaomi, Motorola, Google Pixel, OnePlus, Oppo, etc. Compatibilidade efetiva depende de câmara, autofocus, Camera2 e recursos do equipamento.
- **CameraX 1.4.2** para preview e processamento contínuo. Preferência pela câmara traseira; resolução de análise solicitada 1920×1080 (pode variar por equipamento).
- **ML Kit Barcode Scanning 17.3.0**, versão integrada no APK (não requer descarregar o modelo no primeiro arranque).
- Descodificação QR Code, Data Matrix, EAN/UPC, Code 128/39/93, ITF, Codabar, PDF417, Aztec e outras simbologias suportadas pelo ML Kit.
- O Data Matrix tem a particularidade de exigir que o código intersete o centro da imagem para ser reconhecido pelo ML Kit.
- Dados **locais SQLite**, sem permissões de Internet nem transmissão de códigos para terceiros. Exportação JSON Lines por Android Storage Access Framework.
- Não usa dependências proprietárias Samsung. **Não requer Internet para ler e guardar depois de instalada**.

## Compilar e instalar

1. Abrir a pasta `android/` no Android Studio atualizado, com **JDK 17**, Android SDK 35 e Gradle compatível.
2. Sincronizar o Gradle; o Android Studio pode descarregar dependências na primeira compilação.
3. Executar a configuração `app` num telemóvel Android real com câmara traseira.
4. Aceitar permissão da câmara.
5. Escolher ENTRADA ou SAÍDA, apontar ao código. A leitura regista-se imediatamente; a câmara permanece aberta para o código seguinte.
6. Fazer gesto de pinça para zoom manual quando necessário. Vibração curta indica um registo.
7. Exportar os registos em TXT/JSONL através do seletor de ficheiros Android.

**Este commit é código-fonte de protótipo e não contém APK compilado, Gradle Wrapper ou testes físicos.** Necessita de build e validação nos telemóveis alvo antes de ser utilizado em produção.

## Critérios mínimos de aceitação para utilização intensiva

- Testar QR, Data Matrix, EAN-13, Code 128, UPC e exemplares muito pequenos, incluindo os enviados no chat, em diferentes distâncias e luzes.
- Medir latência, taxa de sucesso, taxa de falsos positivos, focagem e consumo energético durante sessões longas.
- Testar pelo menos Samsung S24, um Xiaomi/Redmi e um Motorola/Pixel, e verificar funcionamento em Android 6/10/13/16.
- Rever política de duplicados: atualmente, mesmo valor+formato+movimento é ignorado durante **2,2 segundos**; leituras repetidas deliberadas após esse prazo são registadas.
- Definir requisitos para proteção/recuperação de dados, sincronização futura e atualizações seguras.

## Limitações atuais

- Sem zoom automático inteligente, deteção de áreas problemáticas, lanterna ou toque para focar; CameraX usa o autofocus disponibilizado pelo dispositivo.
- Sem histórico navegável na interface nem sincronização PostgreSQL. O contador e a exportação estão implementados.
- A gravação local não é encriptada ao nível da aplicação e a política Android de backup está desativada. Proteger os equipamentos e exportar regularmente.
- O motor ML Kit melhora as possibilidades face ao leitor web, mas **não garante equivalência ao leitor nativo Samsung**.

## Image quality and benchmark protocol (2026-10-31)

- Analysis requests **1600×1200 (4:3)** YUV; CameraX may select a different supported resolution. The ML Kit input uses the original camera buffer, not a screenshot of the preview.
- Preview uses `FIT_CENTER` so it is not visually cropped; this does not change the sensor frame. GS1 Data Matrix must intersect the image center for ML Kit recognition.
- Tap the symbol for CameraX focus/metering; use torch where needed. Automatic zoom suggestions are bounded to 3×; zoom can trade detail for noise on some devices.
- The UI now shows **ML Kit decode time** of the accepted analysis frame. This is **not** end-to-end scan latency. For acceptance testing, measure external elapsed time from presenting a code to a successful saved record.
- Benchmark in equal lighting/distance against each phone's stock scanner on **at least 30 trials per symbol**, using EAN-13, EAN-8, Code 128, QR and very small GS1 Data Matrix.
- Report p50/p95 end-to-end latency, first-pass success, wrong-code rate, autofocus recovery, battery/heat after extended scanning and number of dropped/duplicate events.
- Do not call the build production-ready until the CI APK is successfully produced and the trial matrix passes on at least three different Android brands. The code and configuration changes have **not** been verified on-device from ChatGPT.

## Regras de qualidade e segurança do motor de leitura (2026-12-29)

1. **Descodificar antes de registar.** Nunca derivar identificadores GS1 do OCR da embalagem; utilizar sempre o valor efetivamente descodificado. Preservar zeros iniciais, separadores GS1 e caracteres de controlo no payload original.
2. **Dois percursos de captura.** Leitura contínua com CameraX/ML Kit e alternativa Google Code Scanner quando suportada por Play services. O modo Google não substitui uma sessão de leitura contínua.
3. **Fotografias de alta resolução.** Aplicar orientação EXIF, analisar imagem completa e regiões sobrepostas; evitar aumentar artificialmente a resolução. A fotografia pode ter vários códigos: o utilizador tem de escolher quais registar.
4. **Integridade.** Validar check digits GS1 Mod-10 em EAN-13, EAN-8 e UPC-A; não remover zeros iniciais. Persistir o evento antes de confirmar visualmente/hapticamente a leitura. A supressão de duplicados só se aplica após gravação bem-sucedida.
5. **Desempenho e memória.** Uma análise CameraX de cada vez, estratégia KEEP_ONLY_LATEST e fecho garantido de ImageProxy. Descartar imagens muito grandes mediante downsampling controlado e recortes que preservem os pixels do código.
6. **Segurança e privacidade.** Leitura e armazenamento locais, sem abrir URLs descodificados automaticamente, sem telemetria contendo valores dos códigos e sem publicar fotografias de embalagens reais com números de série em repositórios públicos.
7. **Validação obrigatória.** Testes unitários da lógica de checksum; compilar APK; testar EAN/QR/Data Matrix em condições repetíveis. Medir a latência do primeiro reconhecimento e do registo guardado, taxa de leitura, falsos positivos e comportamento com códigos repetidos. Verificar no mínimo três fabricantes Android.

**Estado do projeto:** código-fonte atualizado. Não declarar equivalência ao leitor Samsung sem APK compilado e benchmark real; a interface web continua a ter limitações de acesso à câmara e não utiliza a implementação Android.

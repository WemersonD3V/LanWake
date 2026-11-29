# LanWake

App Android livre e de código aberto (MIT) para **Wake-on-LAN** e **comandos SSH**.
Sem contas, sem anúncios, sem rastreamento e sem planos pagos: tudo fica no aparelho.

## Funcionalidades

- **Dispositivos LAN e WAN**: MAC, broadcast, porta WOL, senha SecureOn, rajada de 1–10 pacotes,
  envio pela internet via roteador (porta redirecionada) e envio pelo túnel VPN ativo.
- **Status online/offline** por ICMP, porta TCP escolhida ou portas comuns; atraso de verificação ajustável.
- **Aviso fora da LAN** e confirmação opcional antes de ligar.
- **Varredura da rede** local (sub-rede do Wi-Fi/Ethernet) com hostname e, quando o Android permite, MAC.
- **Comandos SSH** (JSch) com senha ou chave, verificação da chave do host (TOFU) e alerta se ela mudar,
  teste de conexão e código de saída.
- **Chaves SSH**: gerar (ECDSA 256/384/521, RSA 2048/3072/4096) ou importar (com frase secreta), copiar a pública.
- **Agendador**: uma vez, a cada N minutos, de hora em hora, diário, semanal ou mensal, com fuso horário e notificação.
- **Monitor**: verificação periódica, gatilho após N falhas, notificação e/ou WOL automático.
- **Widgets** de WOL (com indicador de status) e de SSH.
- **Plug-in Locale/Tasker** (Tasker, MacroDroid, Locale, Automate), protegido por token secreto.
- **Bloqueio do app** com PIN de 6 dígitos (PBKDF2), biometria, pausa após tentativas erradas e
  redefinição pelo bloqueio de tela do aparelho.
- Tema claro/escuro/sistema (cores dinâmicas no Android 12+), inglês e português.

Segredos (senhas SSH, chaves privadas, frases secretas) são cifrados com AES-GCM usando uma chave do
Android Keystore. O restante fica em `files/state.json`. O backup automático do Android está desativado.

## Compilar

Requisitos: JDK 17+ e Android SDK (plataforma 35).

```bash
# local.properties
sdk.dir=C:\\Users\\<você>\\Android\\Sdk

./gradlew assembleDebug        # APK em app/build/outputs/apk/debug/
./gradlew testDebugUnitTest    # testes de lógica (pacote mágico, agendamento, sub-rede)
```

Para um APK de release, crie uma keystore e configure `signingConfigs` em `app/build.gradle.kts`.

## Limitações conhecidas

- Android 10+ bloqueia a leitura da tabela ARP: a varredura encontra IP e hostname, mas o MAC
  geralmente precisa ser digitado.
- Verificações do monitor usam alarmes; com economia de bateria agressiva podem atrasar.
- Chaves Ed25519 importadas podem não ser suportadas pelo JSch no Android sem provedor extra.

## Estrutura

```
app/src/main/java/io/github/lanwake/
  data/      modelos e armazenamento (JSON atômico)
  net/       WOL, status, sub-rede e varredura
  ssh/       execução SSH, chaves
  security/  cofre de segredos (Keystore) e bloqueio por PIN
  work/      agendador, monitor, notificações, receivers
  widget/    widgets da tela inicial
  plugin/    plug-in Locale/Tasker
  ui/        telas em Jetpack Compose
```

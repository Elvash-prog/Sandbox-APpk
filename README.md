# Despertador CLT

App Android de despertador para quem trabalha em escala: **12x36**, 24x48, 24x72, 2x2, 4x4, 6x2, 5x2, 6x1, uma escala personalizada ou dias da semana escolhidos. Tem temas de cores e dá para pôr uma foto ou GIF na tela do alarme.
Você informa **um dia** em que trabalha e o horário, e o alarme passa a tocar **só nos dias de plantão**, um dia sim, um dia não, para sempre. Não precisa ficar ligando e desligando alarme no despertador comum.

## Baixar

Baixe o **DespertadorCLT.apk** em [Releases → Despertador CLT (última versão)](../../releases/tag/despertador-latest) pelo celular e instale. O Android vai pedir para permitir "instalar apps desconhecidos" do navegador.

O APK é gerado sozinho pelo GitHub Actions a cada mudança no código (`.github/workflows/build-android.yml`).

## Telas

Prints automáticos de todas as telas (tirados num emulador a cada mudança no visual): [Releases → Prints das telas](../../releases/tag/screenshots).

## Como usar

Na primeira vez, o app pergunta quando é o seu próximo plantão (**Hoje**, **Amanhã** ou **Outro dia**). O app tem 3 abas:

### 🏠 Início
- **Cartão laranja:** o próximo alarme e quanto falta. A chave liga/desliga tudo.
- **Seus próximos dias:** os 14 dias seguintes, com plantão (laranja), FT (roxo), folga (cinza) e pulado (vermelho). **Toque num dia** para pular o alarme ou marcar FT.
- **FT · plantão extra:** *Amanhã*, *Vários dias* (toque em quantos dias quiser) ou *Período* (toque no primeiro e no último dia, ex.: um mês cobrindo férias). A FT toca no mesmo horário e depois a escala volta ao dia sim, dia não.
- **Próximos alarmes:** a lista do que vai tocar.

### 📅 Mês
O mês inteiro colorido, com o resumo (plantões, FTs, pulados). **Compartilhar como imagem** manda a escala do mês pelo WhatsApp, por exemplo.

### ⚙️ Ajustes
- **Escala:** dia de plantão, início do plantão e horário do alarme (se for depois do início, toca na véspera).
- **Alarme:**
  - toque, soneca e vibrar
  - **volume crescente**: começa baixinho e sobe
  - **alarme de reforço**: depois de desligar, toca de novo em X min se você não tocar em *Estou acordado* na notificação
  - **aviso na véspera**: "Amanhã tem plantão às 07:00", com botão *Não tocar amanhã*
  - testar
- **Backup:** salvar/restaurar uma cópia das configurações. Instalando versão nova **por cima**, nada se perde.

Quando o alarme toca, aparece uma tela por cima do bloqueio com **Soneca** e **Desligar**. Se ninguém mexer, ele para depois de 10 minutos e entra em soneca.

## Permissões

- **Notificações** e **tela cheia**: para o alarme aparecer com a tela bloqueada. Se faltar alguma, o app mostra um aviso com o botão *Resolver*.
- **Alarmes exatos**: o app usa o mesmo tipo de alarme do relógio do Android (aparece o reloginho na barra de status), que funciona mesmo com economia de bateria.
- Depois de reiniciar o celular, o alarme é reagendado sozinho.
- **Xiaomi/POCO/Redmi, Samsung, Motorola etc.:** se o alarme não tocar, deixe o app sem restrição de bateria e, nos Xiaomi, ligue a *Inicialização automática*.

## Para desenvolver

Projeto Kotlin puro (sem bibliotecas extras), `minSdk 26` (Android 8.0).

```
./gradlew testDebugUnitTest   # testes da lógica da escala
./gradlew assembleDebug       # gera app/build/outputs/apk/debug/app-debug.apk
```

- `ShiftSchedule.kt`: cálculo dos dias de plantão e do próximo alarme (testado em `ShiftScheduleTest.kt`).
- `AlarmScheduler.kt`: agenda no Android (`setAlarmClock`).
- `AlarmService.kt` / `AlarmActivity.kt`: toca o som e mostra a tela do alarme.
- `keystore/debug.keystore`: chave de debug fixa (não é segredo), para cada APK novo instalar por cima do anterior.

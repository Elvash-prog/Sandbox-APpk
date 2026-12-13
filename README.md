# Despertador 12x36

App Android de despertador para quem trabalha em **escala 12x36** (12 horas de plantão, 36 de folga).
Você informa **um dia** em que trabalha e o horário, e o alarme passa a tocar **só nos dias de plantão**, um dia sim, um dia não, para sempre. Não precisa ficar ligando e desligando alarme no despertador comum.

## Baixar

Baixe o **Despertador12x36.apk** em [Releases → Despertador 12x36 (última versão)](../../releases/tag/despertador-latest) pelo celular e instale. O Android vai pedir para permitir "instalar apps desconhecidos" do navegador.

O APK é gerado sozinho pelo GitHub Actions a cada mudança no código (`.github/workflows/build-android.yml`).

## Telas

Prints automáticos de todas as telas (tirados num emulador a cada mudança no visual): [Releases → Prints das telas](../../releases/tag/screenshots).

## Como usar

Na primeira vez, o app pergunta quando é o seu próximo plantão (**Hoje**, **Amanhã** ou **Outro dia**). Depois disso:

- O **cartão laranja** mostra o próximo alarme e quanto falta. A chave dele liga/desliga tudo.
- A faixa **Seus próximos dias** mostra os 14 dias seguintes: plantão (laranja), FT (roxo), folga (cinza) e pulado (vermelho). **Toque num dia** para pular o alarme ou marcar FT.

Passo a passo:


1. Em **Minha escala**, toque em *Hoje é plantão* ou *Amanhã é plantão* (ou escolha qualquer dia de plantão no calendário, pode ser até um que já passou).
2. Ajuste o **início do plantão** (ex.: 07:00 para o diurno, 19:00 para o noturno) e o **horário do alarme**.
   - Se o alarme for depois do início do plantão (ex.: alarme 23:00 para plantão 06:00), ele toca **na véspera**.
3. Deixe **Alarme ligado** ativado. O cartão de cima mostra quando o próximo alarme vai tocar.
4. Em **Próximos plantões**, toque num dia para **pular** o alarme dele (férias, troca de plantão, atestado). Toque de novo para voltar.
5. Em **FT (plantão extra)**, marque os dias de folga em que você vai trabalhar. O alarme toca neles no mesmo horário dos plantões e, quando acabam, a escala volta ao dia sim, dia não.
   - **FT amanhã**: para cobrir só o dia seguinte.
   - **Escolher dias…**: abre um calendário onde você toca em quantos dias quiser (ex.: 3 FTs separadas no mês) e salva tudo de uma vez. Dá para trocar de mês com ‹ › e tocar de novo num dia para desmarcar.
   - **FT num período…**: escolhe o primeiro e o último dia (ex.: um mês inteiro cobrindo férias) e o alarme toca **todo dia** nesse período.
   - Na lista de próximos plantões as FTs aparecem em laranja. Toque numa FT para desmarcá-la, ou use **Remover FTs** para limpar todas.
6. Use **Testar o alarme agora** para conferir o som e a tela.

Quando toca, aparece uma tela por cima do bloqueio com **Soneca** e **Desligar**. Se ninguém mexer, para depois de 10 minutos e entra em soneca.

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

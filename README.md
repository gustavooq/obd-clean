# OBD Clean (`v1.0`)

Painel digital automotivo, computador de bordo Flex, alertas inteligentes e diagnóstico OBD-II offline em **Kotlin + Jetpack Compose + Material 3**, seguindo o DNA visual **OEM Clean** do `car-launcher-minimal`.

## Principais Recursos (v1.0)
- **Painel Digital OEM Clean (3 Layouts Curados com Slots Trocáveis):**
  - *Cluster Principal* (2 mostradores hero + 4 cartões), *Grade Técnica* (8 cartões) e *Minimalista Estrada* (4 métricas gigantes), responsivos para **Central Multimídia (landscape)** com `NavigationRail` e **Celular (portrait)** com `NavigationBar`.
  - Toque longo em qualquer mostrador/cartão (ou botão `Slots`) para trocar o sensor por qualquer PID suportado pelo veículo.
- **Motor ELM327 Resiliente a Clones v1.5 / v2.1:**
  - Bluetooth Classic (SPP) com fallback RFCOMM inseguro, listando dispositivos já pareados (sem exigir permissão de GPS no Android 8–11).
  - Inicialização defensiva (`ATZ`→`ATWS`, tolerância a `?`), autodescoberta de PIDs (`0100`/`0120`/`0140`/`0160` com OR multi-ECU), detecção de protocolo via `ATDPN`, modo rápido CAN (`+1`) adaptativo, fila exclusiva (`Mutex`) para evitar colisões entre polling e DTCs, **Modo Compatibilidade Clones** e **Log ELM327 copiável**.
  - **Modo Simulador embutido** (6 cenários: *Rodagem Normal*, *Motor Frio*, *Superaquecimento*, *Falha Alternador*, *Com DTCs* e *Ignição Desligada*) funcionando sem carro e sem exigir permissão Bluetooth.
- **Computador de Bordo Flex (Viagem Atual):**
  - Integração trapezoidal de distância, tempo ativo/movimento, velocidades média/máxima, temp. máxima da água e consumo instantâneo/médio com cascata `015E` → `MAF` → **Speed-Density (`MAP + IAT + RPM`)**.
  - Presets **Gasolina E27 / Etanol E100 / Diesel** com atalho rápido na aba Viagem, heurística de **cut-off (DFCO)**, calibração (%) e snapshot salvo automaticamente no DataStore a cada ~30 s.
- **Alertas Inteligentes & Banner Flutuante:**
  - Regras com debounce e histerese (Superaquecimento aviso/crítico, Falha de Alternador, Sobrecarga, Bateria Fraca motor desligado, Motor Frio em giro alto e MIL ativa) + silenciar na viagem.
  - `ObdForegroundService` (`connectedDevice`) com proteção de bateria (backoff 5 s → 15 s e parada após 15 min em *Aguardando Ignição*, ou 3 min fora de alcance Bluetooth) e **banner flutuante OEM Clean (`SYSTEM_ALERT_WINDOW`)** sobre Waze/Maps com fallback automático para notificação heads-up e alerta sonoro com *ducking*.
- **Diagnóstico DTC 100% Offline (PT-BR):**
  - Leitura `Mode 03`/`07`/`0101`, banco embarcado `dtc_ptbr.json` + decodificador estrutural **SAE J2012** completo, limpeza `Mode 04` com confirmação em 2 passos e botão de **Copiar / Compartilhar Relatório** pronto para WhatsApp ou IA.

## Como Compilar e Testar
```powershell
# Testes unitários e APK de debug
.\gradlew.bat testDebugUnitTest assembleDebug

# Testes unitários e APK Release otimizado (R8)
.\gradlew.bat testReleaseUnitTest assembleRelease
```

O APK otimizado é gerado em: `app/build/outputs/apk/release/app-release.apk`.

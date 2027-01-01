# Army of Two: The Devil's Cartel — Recomp Mobile (Android / ReXGlue v0.16.1)

> **PT-BR** | Recompilação estática nativa para **Android (`arm64-v8a` / Vulkan)** de *Army of Two: The Devil's Cartel* (Xbox 360), reconstruída sobre o **ReXGlue SDK v0.16.1** com otimizações multi-GPU (**Adreno, Mali/Immortalis e Samsung Xclipse**), launcher tático completo e controles touch/giroscópio feitos sob medida para a dinâmica de combate em cobertura do jogo.
>
> **EN** | Native static recompilation of *Army of Two: The Devil's Cartel* (Xbox 360) for **Android (`arm64-v8a` / Vulkan)**, rebuilt on **ReXGlue SDK v0.16.1** with multi-GPU optimization (**Adreno, Mali/Immortalis, and Samsung Xclipse**), a full tactical launcher, and bespoke touch + gyroscope controls tailored to AO2's cover-shooter gameplay.

---

## Aviso Legal / Legal Notice

Este repositório **não contém nenhum arquivo protegido por direitos autorais** do jogo (nenhum `.xex`, `.iso`, textura, áudio, Title Update, DLC ou código recompilado gerado em `generated/`). Você deve fornecer sua própria cópia legal de *Army of Two: The Devil's Cartel* (Xbox 360, Title ID `454109AB`) e o **Title Update 1**.

---

## O Que Há de Novo na Arquitetura Mobile v2

### 1. Motor ReXGlue SDK v0.16.1 + Patches Multi-GPU Enxutos (36 → 5 patches)
- Migração completa da base legada `v0.10.0` (Windows-only) para **ReXGlue SDK `v0.16.1`** (`62ca06cdb403dcd7c3b87407d8295d6ec90d5e60`), aproveitando melhorias nativas de upstream (interrupções lock-free, `vexptefp` exato, mixagem XMA estéreo + `StreamGuard`, compilação assíncrona de shaders, fallback de memexport em compute shader, montagem STFS in-place sem duplicar armazenamento e alvo `REX_PLATFORM_ANDROID`).
- Série limpa de **5 patches** em [`thirdparty/patches/`](thirdparty/patches/README.md):
  1. `0001-android-multi-gpu-vulkan-compatibility.patch`: Torna `vertexPipelineStoresAndAtomics`, `geometryShader` e `fillModeNonSolid` opcionais no Android, desativa `sparse_shared_memory` por padrão no mobile e expõe flags Xenos de AO2DC.
  2. `0002-android-custom-vulkan-driver-adrenotools.patch`: Carregamento opcional de drivers **Mesa Turnip** via `libadrenotools` com fallback seguro para `libvulkan.so` do sistema.
  3. `0003-ao2dc-title-update-xexp-and-codegen.patch`: Suporte a patches `.xexp` do Title Update 1 (`UPDATE:\<name>.xexp`) e `REX_UPDATE_DATA_ROOT`.
  4. `0004-ao2dc-vulkan-hdr-ssao-readback-and-async-occlusion.patch`: Correção de expoente HDR 16-bit no resolve, supressão do SSAO quebrado no Xenos (+FPS e visual limpo), filtro de readback (`"38"`) e consultas de oclusão assíncronas (elimina travamentos em flares).
  5. `0005-vulkan-persistent-pipeline-cache.patch`: `VkPipelineCache` persistente em disco (`REX_PIPELINE_CACHE_PATH`) para reduzir engasgos de compilação após o primeiro carregamento.

### 2. Desempenho & Estabilidade Mobile (C++ / JNI / ARM64)
- **Hooks de produção portados para ARM64/POSIX**: `frame_rate_hook.cpp` (30 / 40 / 60 FPS com passos de *catch-up* configuráveis), `task_wait_hook.cpp` (`yield` ARM64), `stale_bind_guard.cpp`, `emitter_buffer_guard.cpp` e `customize_slot_guard.cpp`.
- **Perfil slim mobile (`config/ao4_main_functions_tu1_mobile.toml`)**: Remove os 76 probes diagnósticos exclusivos de Win32/x64, eliminando overhead no ARM64.
- **Afinidade Big/Prime Core + Android 12+ ADPF (`src/android/ao2dc_perf_affinity.cpp`)**: Mantém a thread principal do jogo nos núcleos de maior desempenho e reporta tempos de quadro ao `APerformanceHintManager` (resolução dinâmica via `dlsym`).
- **Save Store 100% multiplataforma (`src/save_store.cpp`)**: SHA-256 FIPS 180-4 puro em C++ (sem `BCrypt`), locks POSIX reentrantes (`flock`) e backups seguros com snapshot pré-restauração.
- **Montagem In-Place do Pack HD (1,4 GB) e DLCs**: Monta diretamente os pacotes STFS sem copiar gigabytes extras no armazenamento interno.
- **Isolamento de Processo (`:game`) + Gravador de Crash Nativo**: Encerra o estado Vulkan/Xenos de forma limpa a cada sessão e registra sinais (`SIGSEGV`/`SIGABRT`/`SIGBUS`/`SIGILL`) em `logs/last_crash.txt`.

### 3. Matriz de Compatibilidade Multi-GPU

| Família GPU | Driver Recomendado | Otimizações Automáticas Aplicadas |
| --- | --- | --- |
| **Qualcomm Adreno 6xx** | Mesa Turnip (`.zip` via AdrenoTools) | `TU_DEBUG=push_consts_per_stage`, `FD_DEV_FEATURES` UBWC em Samsung/Xiaomi, 480p–540p |
| **Qualcomm Adreno 7xx** | Mesa Turnip (`.zip` via AdrenoTools) | `sysmem` / `noconform` configuráveis, Dynamic Rendering, 540p–720p (40–60 FPS) |
| **Qualcomm Adreno 8xx** | Vulkan do Sistema ou Turnip Gen8 | Dynamic Rendering + Mailbox, 720p 60 FPS |
| **ARM Mali / Immortalis** | Vulkan do Sistema | Compute memexport fallback, expansão de primitivas em Vertex Shader, `sparse_shared_memory=false`, 2 threads de pipeline |
| **Samsung Xclipse (AMD RDNA)** | Vulkan do Sistema | Dynamic Rendering + Mailbox present, compute memexport, `sparse_shared_memory=false` |

### 4. Controles Touch Táticos, Giroscópio & Interface (PT-BR + EN)
- **Launcher Tático Bilíngue (PT-BR / EN)** com detecção automática de GPU, 4 perfis rápidos (*Bateria 30*, *Equilibrado 540p*, *120Hz 40 FPS*, *Máx 60 FPS*), extrator nativo de **ISO Xbox 360 (XISO/XGD2/XGD3)** em Java puro, verificador criptográfico SHA-256, gerenciador de drivers Turnip, backups de saves e diagnóstico.
- **HUD Tático Feito para *Army of Two: The Devil's Cartel***:
  - Analógico esquerdo flutuante com **Auto-Corrida (*Roadie Run*)** ao empurrar acima de 88% para frente.
  - Câmera **Drag-to-Look** na metade direita (inclusive segurando o botão de tiro!), com sensibilidades independentes para **Hip-Fire** e **ADS (Mira)**.
  - Botão de **COBERTURA (`A`)** ampliado, gatilho **OVERKILL (`RB`)** em destaque carmesim, **SNAP (`LT+RT`)**, **RELOAD (`X`)**, **TROCAR ARMA (`Y`)**, **GRANADA (`LB`)**, **CORPO A CORPO (`B`)** e **TROCA DE OMBRO (`RS`)**.
  - **Barra de Comandos do Parceiro IA (`D-Pad`)**: *AVANÇAR (`↑`)*, *REAGRUPAR (`↓`)*, *MANTER (`←`)* e *AGGRO/FLANQUEAR (`→`)*.
  - **4 Presets** (*2 Dedos Tático*, *3 Dedos Claw*, *4 Dedos Pro*, *Xbox Clássico*) + **Editor Interativo na Tela** (arraste, redimensione, oculte/exiba e salve em JSON).
  - **Alternância Instantânea Combate ↔ Menu** para personalizar máscaras e armas com conforto.
  - **Mira por Giroscópio** (*Desligado* / *Somente em ADS* / *Sempre Ativo*) com compensação de rotação landscape e filtro anti-tremor.
  - **Retorno Háptico** (rumble do Xbox 360 convertido para `VibratorManager`), ocultação automática do HUD ao usar controle Bluetooth/USB-C, **HUD de Telemetria (FPS / 1% Low / ms / Temp SoC / Sparkline)** e **Drawer Tático In-Game**.

---

## Compilação Rápida / Quick Build

Consulte [`BUILDING.md`](BUILDING.md) para o guia completo passo a passo.

```bash
# 1. Testar camada C++ multiplataforma (sem precisar do dump do jogo)
cmake --preset host-tests && cmake --build --preset host-tests
ctest --test-dir out/build/host-tests --output-on-failure

# 2. Compilar e testar o APK Shell Android (UI, HUD Tático, Giroscópio, Extrator ISO)
./tools/android/build_apk_shell.sh

# 3. Compilar o APK completo com runtime nativo arm64-v8a (requer dump legal + TU1 + Android NDK)
./tools/android/setup_sdk.sh
./tools/android/build_android.sh Release
```

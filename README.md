# Visual Assistant — Detector de Objetos para Personas con Discapacidad Visual

![Platform](https://img.shields.io/badge/Android-Kotlin-7F52FF?logo=kotlin&logoColor=white)
![CameraX](https://img.shields.io/badge/CameraX-1.4.1-3DDC84?logo=android&logoColor=white)
![LiteRT](https://img.shields.io/badge/Google_LiteRT-YOLOv8n_INT8-FF6F00?logo=tensorflow&logoColor=white)
![Offline](https://img.shields.io/badge/Edge_AI-100%25_Offline-2E7D32)

Aplicación móvil nativa para Android que identifica obstáculos en tiempo real y guía al usuario mediante **alertas de voz en español** (objeto, dirección y distancia aproximada) y **patrones de vibración**.

---

## Características Clave

- 📵 **100% sin internet:** Corre directo en el teléfono (*Edge AI*), sin latencia de red, sin costos de servidores en la nube y con privacidad total.
- ⚡ **Modelo cuantizado a INT8 (3.5 MB):** Comprimido desde YOLOv8 Nano FP32 (12.5 MB) a 8 bits, logrando **25 FPS fluidos** con menos memoria y menos calentamiento.
- 🔄 **Selector de hardware en vivo (CPU / GPU / NPU):** Alterna el procesador de IA sin reiniciar la app, con **respaldo automático (*fallback*) a CPU** si el teléfono no soporta GPU o NPU.
- 🎯 **Filtro anti-alucinaciones:** De las 80 clases originales filtra solo **20 obstáculos útiles** en español y exige **3 cuadros consecutivos** antes de anunciarlos.
- 📐 **Inteligencia espacial (0 ms):** Calcula la dirección (*izquierda / al frente / derecha*) y estima la distancia en metros con geometría de cámara, sin sensores extra.
- 🔊 **Retroalimentación multisensorial:** Voz nativa (*Text-to-Speech*) que nunca se atropella al hablar y vibración según el peligro (doble pulso intenso si el obstáculo está muy cerca).
- 📊 **Capa visual y telemetría (Overlay + HUD):** Cajas de colores por urgencia (rojo, naranja, verde) junto con hardware activo, latencia (ms) y FPS en tiempo real.

---

## Arquitectura de 3 Hilos

Si la cámara, la inteligencia artificial y la voz compartieran el mismo hilo de ejecución, la pantalla se trabaría cada vez que el teléfono pensara o hablara. La app separa el trabajo en **3 hilos independientes en paralelo**:

### Hilo 1: Captura de Video (CameraX)
- **Vista previa + Análisis en paralelo (`Preview` + `ImageAnalysis`):** Muestra el video fluido en pantalla mientras envía copias de cada fotograma en segundo plano a la IA.
- **Control de congestión (`KEEP_ONLY_LATEST`):** Si llega un fotograma nuevo mientras la IA sigue ocupada con el anterior, descarta los viejos automáticamente para que nunca se acumule retraso (*lag*).
- **Conciencia del ciclo de vida (`bindToLifecycle`):** Apaga el sensor de cámara automáticamente al minimizar la app y lo reanuda al volver, ahorrando batería y evitando sobrecalentamiento.

### Hilo 2: Motor de IA / Inferencia (LiteRT + YOLOv8n INT8)
- **Aceleradores de hardware seleccionables en vivo:**
  - **CPU (4 hilos / XNNPACK):** Procesador principal del teléfono. Funciona en el 100% de los dispositivos y sirve como respaldo automático; con INT8 aprovecha operaciones optimizadas para alcanzar 25 FPS.
  - **GPU (OpenCL):** Procesador gráfico del teléfono. Paraleliza las operaciones matemáticas de la red neuronal en menos milisegundos, logrando la menor latencia (19 ms) sin saturar la CPU.
  - **NPU (NNAPI):** Procesador neuronal dedicado a tareas de IA. Diseñado para aritmética en enteros (INT8), permite delegar la inferencia fuera de la CPU y GPU.
- **Cambio seguro y respaldo automático (*Thread-Safe* + *Fallback*):** Un candado de concurrencia asegura que cambiar de botón nunca choque con un fotograma a media inferencia. Si la GPU o NPU fallan o no son compatibles, la app cae en silencio a CPU sin cerrarse.
- **Diseño modular (*Plug & Play*):** El motor está separado detrás de una interfaz común, permitiendo reemplazar el modelo en el futuro sin reescribir la cámara ni la interfaz.

### Hilo 3: Filtro Espacial, Voz y Vibración (+ Capa Visual)
- **Ejecución aislada:** Corre en su propio hilo para que hablar o vibrar nunca frene el video ni la detección de objetos.
- **Filtro anti-alucinaciones:** De las 80 clases originales solo conserva **20 obstáculos útiles** traducidos al español (umbral de confianza 55%) y exige **3 cuadros seguidos** antes de dar un objeto por real.
- **Inteligencia espacial:** Ubica el objeto horizontalmente (*izquierda / al frente / derecha*) y calcula su distancia aproximada en metros usando el tamaño aparente en cámara.
- **Voz inteligente sin saturación (TTS):** Espera a terminar cada frase antes de iniciar otra, aplica tiempos de espera (*cooldown*) y balancea prioridad inmediata (obstáculos muy cercanos al frente) con rotación del resto del entorno.
- **Vibración diferenciada por urgencia:** Doble pulso rápido si el obstáculo está muy cerca (< 1.5 m), pulso simple si está cerca y solo voz si está lejos.
- **Capa visual (`OverlayView` + HUD):** Dibuja cajas con semáforo de urgencia (rojo, naranja, verde), etiqueta en español y distancia, manteniéndose debajo del HUD de telemetría y los botones táctiles.


---

## Video Demo

> **Instrucción rápida:** Edita este `README.md` desde la web de GitHub, borra esta cita y **arrastra tu archivo `.mp4` aquí abajo**. GitHub generará un reproductor nativo sin aumentar el peso de tu repositorio.

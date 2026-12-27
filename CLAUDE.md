# TranslateMe

App Android para apuntar palabras de otro idioma, traducirlas y aprenderlas jugando.

## Cómo trabajar (overview §11)
1. Una issue, una rama, una PR.
2. Lee la historia y los documentos que enlaza antes de escribir código.
3. Si falta una decisión técnica, tómala y explícala en la PR. Si falta una de producto, o dos documentos se contradicen sobre qué hace la app, para y pregunta.
4. Si añades una dependencia, cambias una versión o modificas la arquitectura o un patrón, la PR lleva un aviso destacado (`> [!CAUTION]`). Si cambia la arquitectura o un patrón, además lleva ⚠️ en el título, después de la clave.
5. Si la PR cambia algo descrito en `docs/`, su descripción incluye "Documentos por actualizar" con el texto nuevo (si no hay cambios, lo dice). Si cambia la arquitectura, incluye también su ADR.
6. No desactives tests, reglas de lint ni el test de arquitectura para que pase algo.

## Límites
- Nunca fusiones una PR, hagas force push ni subas a `main` o `develop`.
- No publiques versiones, despliegues reglas de Firestore ni gastes dinero.
- El repo es público: ningún secreto, nombre, correo ni captura con datos reales.

## Ramas y commits
- `feature/TRAD-nn-descripcion` desde `develop`; la PR va contra `develop`.
- Commits `TRAD-nn Mensaje en imperativo`.

## Módulos
- `:app`: UI, ViewModels, navegación y grafo de Hilt. Paquete `com.translateme.alvaro`.
- `:data`: biblioteca Android. Todo `internal`, salvo los módulos de Hilt.
- `:domain`: Kotlin puro, sin Android.
- `:app` depende de `:data` solo para Hilt: su código no lo importa.
- Las versiones van en `gradle/libs.versions.toml`, sin alpha, beta ni RC.

## Compilar y probar
Necesita JDK 17 y el SDK de Android (`ANDROID_HOME`), con la plataforma 37.1.

```bash
./gradlew assembleDebug      # APK de debug
./gradlew assembleRelease    # APK de release con R8, sin firmar
./gradlew test               # tests
./gradlew ktlintCheck        # estilo (./gradlew ktlintFormat lo corrige)
./gradlew lint               # Android Lint, con los avisos como errores
```

## Documentos
**Solo están en local**: `docs/` figura en `.gitignore` (ADR 0019). La CI, la nube y un clon nuevo no los tienen, y las búsquedas pueden saltárselos: ábrelos por su ruta. No los subas nunca.

- Historias: `docs/design/user-stories.md` (§11 dice qué leer para cada una)
- Arquitectura: `docs/architecture/overview.md` (§1 dice qué documento manda en cada tema)
- Datos, dominio, cuenta y traducción: `docs/architecture/{data-model,domain,account,translation}.md`
- Decisiones: `docs/architecture/adr/`
- Pantallas y diseño: `docs/design/{screens,user-flows,design-system}.md`
- Producto: `docs/product/` (nombres en `glossary.md`)

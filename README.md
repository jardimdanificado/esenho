# Esenho

Editor de desenho e animação para Android e Linux, com interface Kotlin/Compose,
motor C.

## Compilar

- **Linux:** `./desktop/run.sh` abre o editor; `make linux` gera o pacote com Java
  incluído. Dependências e instruções em [desktop/README.md](desktop/README.md).
- **Android:** `make apk` gera o APK usando JDK 17, Android SDK/NDK e CMake.
- **Motor C:** `make` compila os alvos nativos, incluindo `bin/quadro-svg`.

`package.json` define a versão dos dois aplicativos. Node.js gera os catálogos
nativos com `npm run build:data`; os builds Android e Linux executam essa geração
automaticamente. `node scripts/build-builtin-textures.js` regenera as texturas e
pontas incorporadas ao motor C.

## Verificar

```sh
npm test
make test-native test-parametric
make test-brush-curves test-brush-jni
./desktop/test.sh
```

## Scripting JS

O editor expõe a engine ativa em QuickJS através de `esenho.*` via
`EsenhoScriptEngine` (Android e Desktop, inclusive headless com `--script` /
`--eval`). Guia e cheatsheet completo em [docs/scripting.md](docs/scripting.md).

## Documentação

- [API e arquitetura nativa](docs/API.md)
- [Interface](docs/INTERFACE.md)
- [Pincéis](docs/android-brushes.md)
- [Filtros](docs/filtros.md)
